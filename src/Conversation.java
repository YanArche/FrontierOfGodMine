import com.google.gson.JsonObject;
import javax.swing.*;
import java.awt.Dimension;
import java.io.IOException;

final class Conversation {
    static JPanel page(String friend,Runnable back){
        var panel=Look.clear(new java.awt.BorderLayout(0,10));
        var heading=Look.clear(new java.awt.BorderLayout(12,0));
        var backButton=Look.button("К друзьям",false);
        backButton.addActionListener(e->back.run());
        heading.add(backButton,java.awt.BorderLayout.WEST);
        heading.add(Look.label(friend,20,Look.PAPER,true));
        panel.add(heading,java.awt.BorderLayout.NORTH);
        var history=new JTextArea();
        history.setEditable(false);history.setLineWrap(true);history.setWrapStyleWord(true);
        history.setBorder(Look.pad(12,14));var scroll=Look.scroll(history);scroll.setPreferredSize(new Dimension(435,235));
        var input=new JTextField();var send=Look.button("Отправить",true);var refresh=Look.button("Обновить",false);
        var status=Look.label(" ",13,Look.MUTED,false);
        panel.add(scroll);
        var composer=Look.clear(new java.awt.BorderLayout(8,6));
        composer.add(Look.field("Сообщение",input));
        var actions=Look.clear(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT,6,12));
        actions.add(refresh);actions.add(send);
        composer.add(actions,java.awt.BorderLayout.EAST);
        composer.add(status,java.awt.BorderLayout.SOUTH);
        panel.add(composer,java.awt.BorderLayout.SOUTH);
        java.util.function.Consumer<Boolean> refreshHistory=posting->{
            var body=new JsonObject();String text=input.getText().strip();
            if(posting&&(text.isEmpty()||text.length()>500)){status.setText("Сообщение должно содержать от 1 до 500 символов.");return;}
            body.addProperty("op",posting?"message":"messages");body.addProperty("target",friend);
            if(posting)body.addProperty("body",text);
            send.setEnabled(false);refresh.setEnabled(false);
            new SwingWorker<JsonObject,Void>(){
                protected JsonObject doInBackground()throws Exception{
                    boolean test=AccountPanel.test();
                    var result=AccountPanel.api(test,"/desktop/social",body,AccountPanel.token(test));
                    if(result==null)throw new IOException("Войдите в аккаунт WoidWatch.");
                    return result;
                }
                protected void done(){
                    send.setEnabled(true);refresh.setEnabled(true);
                    try{
                        var out=new StringBuilder();
                        for(var entry:get().getAsJsonArray("messages")){
                            var item=entry.getAsJsonObject();
                            out.append(item.get("sender").getAsString()).append("  ·  ")
                                .append(item.get("body").getAsString()).append('\n');
                        }
                        history.setText(out.toString());history.setCaretPosition(history.getDocument().getLength());
                        if(posting&&input.getText().strip().equals(text))input.setText("");
                        status.setText(out.isEmpty()?"Сообщений пока нет.":" ");
                    }catch(Exception e){status.setText("Переписка недоступна.");}
                }
            }.execute();
        };
        send.addActionListener(e->refreshHistory.accept(true));refresh.addActionListener(e->refreshHistory.accept(false));
        input.addActionListener(e->refreshHistory.accept(true));
        refreshHistory.accept(false);
        return panel;
    }
}
