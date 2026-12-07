import com.google.gson.JsonObject;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class StaffPanel {
    private static final String[] ROLES={"player","moderator","admin"};
    private static final String[] LABELS={"Игрок","Модератор","Администратор"};

    private static String time(JsonObject player,String key,int scale){
        if(!player.has(key))return "—";
        long minutes=player.get(key).getAsLong()/scale/60;
        return "%d ч %02d мин".formatted(minutes/60,minutes%60);
    }

    static void open(JDialog owner){
        var dialog=new JDialog(owner,"Управление аккаунтами VoidWatch",true);
        var panel=Look.dialog(dialog,"Управление аккаунтами","Роли, баланс и сохранённая игровая статистика");
        var status=Look.label("Загрузка…",13,Look.GOLD,false);
        var model=new DefaultTableModel(new String[]{"Игрок","Роль","Монеты","Активность","В игре","PvP"},0){
            @Override public boolean isCellEditable(int r,int c){return false;}
        };
        var players=new JTable(model);players.setRowHeight(30);players.setFillsViewportHeight(true);players.setShowGrid(false);
        players.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        var scroll=Look.scroll(players);
        scroll.setPreferredSize(new java.awt.Dimension(675,260));
        var roles=new JComboBox<>(LABELS);
        var apply=Look.button("Изменить роль",false);
        apply.setEnabled(false);
        var rows=new java.util.ArrayList<JsonObject>();
        var refresh=Look.button("Обновить статистику",false);
        panel.add(scroll);panel.add(refresh);panel.add(roles);panel.add(apply);panel.add(status);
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
                            model.addRow(new Object[]{item.get("name").getAsString(),label,
                                item.has("balance")?item.get("balance").getAsLong():"—",
                                time(item,"active_seconds",1),time(item,"play_ticks",20),
                                item.has("player_kills")?item.get("player_kills").getAsInt():"—"});
                        }
                        String currentRole=data.get("role").getAsString();
                        boolean canEdit=currentRole.equals("owner");
                        roles.setVisible(canEdit);apply.setVisible(canEdit);apply.setEnabled(canEdit);
                        boolean statsSupported=rows.stream().anyMatch(row->row.has("active_seconds"));
                        status.setText(change!=null?"Роль обновлена.":!statsSupported
                            ?"Сервер подтвердил доступ, но пока не отдаёт статистику."
                            :canEdit?"Доступ: владелец.":"");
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
        refresh.addActionListener(event->load.accept(null));
        load.accept(null);
        dialog.pack();dialog.setLocationRelativeTo(owner);dialog.setVisible(true);
    }
}
