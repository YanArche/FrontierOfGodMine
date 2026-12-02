import com.google.gson.JsonObject;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class StaffPanel {
    private static final String[] ROLES={"player","moderator","admin"};
    private static final String[] LABELS={"Игрок","Модератор","Администратор"};

    static void open(JDialog owner){
        var dialog=new JDialog(owner,"Управление аккаунтами WoidWatch",true);
        var panel=Look.dialog(dialog,"Управление аккаунтами","Участники сообщества и права доступа");
        var status=Look.label("Загрузка…",13,Look.GOLD,false);
        var model=new DefaultTableModel(new String[]{"Игрок","Роль"},0){
            @Override public boolean isCellEditable(int r,int c){return false;}
        };
        var players=new JTable(model);players.setRowHeight(30);players.setFillsViewportHeight(true);players.setShowGrid(false);
        players.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        var scroll=Look.scroll(players);
        scroll.setPreferredSize(new java.awt.Dimension(430,240));
        var roles=new JComboBox<>(LABELS);
        var apply=Look.button("Изменить роль",false);
        apply.setEnabled(false);
        var rows=new java.util.ArrayList<JsonObject>();
        panel.add(scroll);panel.add(roles);panel.add(apply);panel.add(status);
        java.util.function.Consumer<JsonObject> load=change->{
            apply.setEnabled(false);
            new SwingWorker<JsonObject,Void>(){
                protected JsonObject doInBackground()throws Exception{
                    boolean test=AccountPanel.test();
                    var token=AccountPanel.token(test);
                    if(change!=null)AccountPanel.api(test,"/desktop/admin/role",change,token);
                    return AccountPanel.api(test,"/desktop/admin/players",new JsonObject(),token);
                }
                protected void done(){
                    try{
                        var data=get();
                        rows.clear();model.setRowCount(0);
                        for(var entry:data.getAsJsonArray("players")){
                            var item=entry.getAsJsonObject();rows.add(item);
                            String role=item.get("role").getAsString();
                            String label=switch(role){
                                case "owner"->"Владелец";
                                case "admin"->LABELS[2];
                                case "moderator"->LABELS[1];
                                default->LABELS[0];
                            };
                            model.addRow(new Object[]{item.get("name").getAsString(),label});
                        }
                        boolean canEdit=data.get("role").getAsString().equals("owner");
                        roles.setVisible(canEdit);apply.setVisible(canEdit);apply.setEnabled(canEdit);
                        status.setText(change==null?"":"Роль обновлена.");
                    }catch(Exception failure){
                        status.setText("Доступ к управлению аккаунтами закрыт или сервис недоступен.");
                    }
                }
            }.execute();
        };
        apply.addActionListener(event->{
            int row=players.getSelectedRow();
            if(row<0){status.setText("Выбери игрока в таблице.");return;}
            if(rows.get(row).get("role").getAsString().equals("owner")){
                status.setText("Роль владельца задаётся на сервере.");return;
            }
            var body=new JsonObject();body.addProperty("id",rows.get(row).get("id").getAsString());
            body.addProperty("role",ROLES[roles.getSelectedIndex()]);
            load.accept(body);
        });
        load.accept(null);
        dialog.pack();dialog.setLocationRelativeTo(owner);dialog.setVisible(true);
    }
}
