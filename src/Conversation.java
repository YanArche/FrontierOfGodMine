import com.google.gson.JsonObject;
import javax.swing.*;
import java.awt.Dimension;
import java.io.IOException;

final class Conversation {
    static void open(JDialog owner,String friend){
        var dialog=new JDialog(owner,"Переписка · "+friend,true);
        var panel=Look.dialog(dialog,friend,"Личная переписка WoidWatch");
        var history=new JTextArea();
        history.setEditable(false);history.setLineWrap(true);history.setWrapStyleWord(true);
        var scroll=new JScrollPane(history);scroll.setPreferredSize(new Dimension(435,235));
        var input=new JTextField();var send=Look.button("Отправить",true);var refresh=Look.button("Обновить",false);
        var status=Look.label(" ",13,Look.MUTED,false);
        panel.add(scroll);panel.add(Look.field("Сообщение",input));panel.add(send);panel.add(refresh);panel.add(status);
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
        dialog.getRootPane().setDefaultButton(send);refreshHistory.accept(false);
        dialog.pack();dialog.setLocationRelativeTo(owner);dialog.setVisible(true);
    }
}
