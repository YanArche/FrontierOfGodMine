import com.google.gson.JsonObject;
import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.HierarchyEvent;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Consumer;

final class Conversation {
    record Message(long id,String sender,String body,long sent){}
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("dd.MM HH:mm");

    static JPanel page(String friend,Runnable back){
        return page(friend,back,ignored->{});
    }

    static JPanel page(String friend,Runnable back,Consumer<JsonObject> readState){
        var panel=Look.clear(new BorderLayout(0,10));
        var heading=Look.clear(new BorderLayout(12,0));
        var backButton=Look.button("К друзьям",false);
        backButton.addActionListener(e->back.run());
        heading.add(backButton,BorderLayout.WEST);
        heading.add(Look.label(friend,20,Look.PAPER,true));
        var older=Look.button("Ранее",false);
        older.setVisible(false);
        heading.add(older,BorderLayout.EAST);
        panel.add(heading,BorderLayout.NORTH);
        var history=new JTextArea();
        history.setEditable(false);history.setLineWrap(true);history.setWrapStyleWord(true);
        history.setBorder(Look.pad(12,14));var scroll=Look.scroll(history);scroll.setPreferredSize(new Dimension(435,235));
        var input=new JTextField();var send=Look.button("Отправить",true);var refresh=Look.button("Обновить",false);
        var status=Look.label("Загрузка…",13,Look.MUTED,false);
        panel.add(scroll);
        var composer=Look.clear(new BorderLayout(8,6));
        composer.add(Look.field("Сообщение",input));
        var actions=Look.clear(new FlowLayout(FlowLayout.RIGHT,6,12));
        actions.add(refresh);actions.add(send);
        composer.add(actions,BorderLayout.EAST);
        composer.add(status,BorderLayout.SOUTH);
        panel.add(composer,BorderLayout.SOUTH);

        var messages=new TreeMap<Long,Message>();
        boolean[] busy={false}, more={false};
        long[] acknowledged={0};
        var bar=scroll.getVerticalScrollBar();
        java.util.function.BooleanSupplier bottom=()->bar.getValue()+bar.getVisibleAmount()>=bar.getMaximum()-18;
        class Controller {
          private String queued;
          private boolean background;
          void request(String operation){
            if(busy[0]){
                if(background&&!operation.equals("poll")&&(queued==null||operation.equals("send")))queued=operation;
                return;
            }
            boolean posting=operation.equals("send"), loadingOlder=operation.equals("older"), silent=operation.equals("poll");
            var body=new JsonObject();String text=input.getText().strip();
            if(posting&&(text.isEmpty()||text.length()>500)){status.setText("Сообщение должно содержать от 1 до 500 символов.");return;}
            if(loadingOlder&&(messages.isEmpty()||messages.firstKey()<=0))return;
            body.addProperty("op",posting?"message":"messages");body.addProperty("target",friend);
            if(posting)body.addProperty("body",text);
            if(loadingOlder)body.addProperty("before",messages.firstKey());
            busy[0]=true;
            background=silent;
            older.setEnabled(false);
            if(!silent){send.setEnabled(false);refresh.setEnabled(false);}
            new SwingWorker<JsonObject,Void>(){
                protected JsonObject doInBackground()throws Exception{
                    boolean test=AccountPanel.test();
                    var result=AccountPanel.api(test,"/desktop/social",body,AccountPanel.token(test));
                    if(result==null)throw new IOException("Войдите в аккаунт VoidWatch.");
                    return result;
                }
                protected void done(){
                    busy[0]=false;
                    send.setEnabled(true);refresh.setEnabled(true);older.setEnabled(true);
                    try{
                        var result=get();
                        int oldHeight=bar.getMaximum(), oldScroll=bar.getValue();
                        boolean pinned=bottom.getAsBoolean(), first=messages.isEmpty();
                        var next=new TreeMap<Long,Message>();
                        long legacy=-10000; boolean modern=true;
                        for(var entry:result.getAsJsonArray("messages")){
                            var item=entry.getAsJsonObject();
                            long id=item.has("id")?item.get("id").getAsLong():legacy++;
                            modern &= id>0;
                            next.put(id,new Message(id,item.get("sender").getAsString(),
                                item.get("body").getAsString(),item.get("sent").getAsLong()));
                        }
                        boolean changed;
                        if(modern){
                            int count=messages.size();
                            messages.putAll(next);
                            changed=messages.size()!=count;
                        }else{
                            changed=!messages.equals(next);
                            if(changed){messages.clear();messages.putAll(next);}
                        }
                        if(loadingOlder||first)more[0]=result.has("hasMore")&&result.get("hasMore").getAsBoolean();
                        older.setVisible(more[0]);
                        if(changed){
                            var out=new StringBuilder();
                            for(var item:messages.values()){
                                var date=Instant.ofEpochSecond(item.sent()).atZone(ZoneId.systemDefault());
                                out.append(item.sender()).append("  ·  ").append(CLOCK.format(date)).append('\n')
                                   .append(item.body()).append("\n\n");
                            }
                            history.setText(out.toString());
                            if(!loadingOlder && (pinned||posting||first))history.setCaretPosition(history.getDocument().getLength());
                            else SwingUtilities.invokeLater(()->bar.setValue(loadingOlder?oldScroll+Math.max(0,bar.getMaximum()-oldHeight):oldScroll));
                        }
                        if(posting&&input.getText().strip().equals(text))input.setText("");
                        status.setText(messages.isEmpty()?"Сообщений пока нет.":" ");
                        var window=SwingUtilities.getWindowAncestor(panel);
                        if(modern&&!loadingOlder&&!messages.isEmpty()&&(pinned||posting||first)
                                &&panel.isShowing()&&window!=null&&window.isActive()&&messages.lastKey()>acknowledged[0]){
                            long through=messages.lastKey();acknowledged[0]=through;
                            new SwingWorker<JsonObject,Void>(){
                                protected JsonObject doInBackground()throws Exception{
                                    boolean test=AccountPanel.test();
                                    var ack=new JsonObject();ack.addProperty("op","read");ack.addProperty("target",friend);ack.addProperty("through",through);
                                    return AccountPanel.api(test,"/desktop/social",ack,AccountPanel.token(test));
                                }
                                protected void done(){
                                    try{var state=Objects.requireNonNull(get());if(panel.isShowing())readState.accept(state);}
                                    catch(Exception ex){if(acknowledged[0]==through)acknowledged[0]=0;}
                                }
                            }.execute();
                        }
                    }catch(Exception e){
                        String cause=e.getCause()==null?e.getMessage():e.getCause().getMessage();
                        status.setText(cause==null?"Переписка недоступна.":cause);
                    }finally{
                        String next=queued;
                        queued=null;
                        if(next!=null&&panel.isShowing())Controller.this.request(next);
                    }
                }
            }.execute();
          }
        }
        var controller=new Controller();
        send.addActionListener(e->controller.request("send"));refresh.addActionListener(e->controller.request("open"));
        input.addActionListener(e->controller.request("send"));older.addActionListener(e->controller.request("older"));
        var poll=new Timer(6500,e->controller.request("poll"));
        panel.addHierarchyListener(e->{
            if((e.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)!=0){
                if(panel.isShowing())poll.start();else poll.stop();
            }
        });
        controller.request("open");
        return panel;
    }
}
