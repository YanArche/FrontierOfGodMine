import com.google.gson.*;
import java.awt.*;
import java.io.*;
import java.nio.file.Files;
import java.time.*;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.*;

final class CommunityTools {
    private static final String[] CATEGORIES={"crash","gameplay","quests","server","launcher","other"};
    private static final String[] CATEGORY_NAMES={"Вылет","Игровой процесс","Квесты","Сервер","Лаунчер","Другое"};
    private static final String[] STATUSES={"new","review","accepted","working","fixed","rejected","duplicate"};
    private static final String[] STATUS_NAMES={"Новый","На рассмотрении","Принят","В работе","Исправлен","Отклонён","Дубликат"};
    private final JDialog dialog;
    private boolean canAward;
    private final JLabel notice=new JLabel(" ");

    static void open(JFrame owner,boolean wallet){
        new CommunityTools(owner,wallet).dialog.setVisible(true);
    }

    private CommunityTools(JFrame owner,boolean wallet){
        dialog=new JDialog(owner,wallet?"Кошелёк · VoidWatch":"Багрепорты · VoidWatch",true);
        var tabs=new JTabbedPane();
        if(wallet)tabs.addTab("Баланс и операции",coins());
        else{
            tabs.addTab("Сообщить о баге",createReport());
            tabs.addTab("Мои багрепорты",reports(false));
        }
        tabs.addChangeListener(event->{
            if(tabs.getSelectedComponent() instanceof JPanel selected
                &&selected.getClientProperty("initialLoad") instanceof Runnable load){
                selected.putClientProperty("initialLoad",null);
                load.run();
            }
        });
        var root=new JPanel(new BorderLayout(8,8));root.setBorder(Look.pad(12,12));
        root.add(tabs);root.add(notice,BorderLayout.SOUTH);
        dialog.setContentPane(root);dialog.setSize(770,610);dialog.setLocationRelativeTo(owner);
        if(wallet){
            var selected=(JPanel)tabs.getSelectedComponent();
            var load=(Runnable)selected.getClientProperty("initialLoad");
            selected.putClientProperty("initialLoad",null);
            load.run();
            new SwingWorker<JsonObject,Void>(){
                protected JsonObject doInBackground()throws Exception{
                    return call("/desktop/admin/players",new JsonObject());
                }
                protected void done(){
                    try{
                        String role=get().get("role").getAsString();
                        if(role.equals("owner")||role.equals("admin"))tabs.addTab("Управление монетами",staffCoins());
                    }catch(java.util.concurrent.ExecutionException ignored){
                        // This endpoint is unavailable to regular players. Their wallet remains usable.
                    }catch(InterruptedException e){Thread.currentThread().interrupt();}
                }
            }.execute();
        }else run(null,()->call("/desktop/feedback/list",new JsonObject()),result->{
            String role=result.get("role").getAsString();
            canAward=role.equals("admin")||role.equals("owner");
            if(!role.equals("player"))tabs.addTab("Обработка багрепортов",reports(true));
        });
    }

    private JsonObject call(String path,JsonObject data)throws Exception{
        boolean test=AccountPanel.test();
        var result=AccountPanel.api(test,path,data,AccountPanel.token(test));
        if(result==null)throw new IOException("Войдите в аккаунт WoidWatch.");
        return result;
    }

    private void run(JButton button,Callable<JsonObject> work,Consumer<JsonObject> success){
        if(button!=null)button.setEnabled(false);
        notice.setText("Загрузка…");
        new SwingWorker<JsonObject,Void>(){
            protected JsonObject doInBackground()throws Exception{return work.call();}
            protected void done(){
                try{notice.setText(" ");success.accept(get());}
                catch(Exception e){
                    var cause=e.getCause()==null?e:e.getCause();
                    notice.setText(cause.getMessage()==null?"Операция недоступна.":cause.getMessage());
                }finally{if(button!=null)button.setEnabled(true);}
            }
        }.execute();
    }

    private static JPanel column(){
        var panel=new JPanel();panel.setBorder(Look.pad(12,12));
        panel.setLayout(new BoxLayout(panel,BoxLayout.Y_AXIS));return panel;
    }

    private JPanel createReport(){
        var panel=column();
        var title=new JTextField();var category=new JComboBox<>(CATEGORY_NAMES);
        var description=new JTextArea(9,42);description.setLineWrap(true);description.setWrapStyleWord(true);
        var attachments=new JLabel("Скриншоты не выбраны");var select=Look.button("Выбрать до трёх PNG или JPG",false);
        var send=Look.button("Отправить багрепорт",false);var clear=Look.button("Убрать вложения",false);
        var chooser=new JFileChooser();chooser.setMultiSelectionEnabled(true);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Изображения PNG и JPG","png","jpg","jpeg"));
        var files=new java.util.ArrayList<File>();
        var draft=new String[]{null,null};
        var titleRow=Look.field("Название",title);
        titleRow.setMaximumSize(new Dimension(Integer.MAX_VALUE,titleRow.getPreferredSize().height));
        category.setMaximumSize(new Dimension(Integer.MAX_VALUE,34));
        var attachmentActions=Look.clear(new FlowLayout(FlowLayout.LEFT,6,0));
        attachmentActions.add(select);attachmentActions.add(clear);attachmentActions.add(attachments);
        panel.add(titleRow);panel.add(Box.createVerticalStrut(8));panel.add(category);
        panel.add(Box.createVerticalStrut(12));panel.add(Look.label("Что случилось и как повторить",13,Look.MUTED,true));
        panel.add(Look.scroll(description));panel.add(attachmentActions);panel.add(send);
        select.addActionListener(e->{
            if(chooser.showOpenDialog(dialog)!=JFileChooser.APPROVE_OPTION)return;
            File[] chosen=chooser.getSelectedFiles();
            if(chosen.length>3){notice.setText("Можно приложить до трёх изображений.");return;}
            files.clear();files.addAll(java.util.List.of(chosen));
            attachments.setText(files.size()+" из 3 · до 1 МБ на изображение");
            draft[0]=null;
        });
        clear.addActionListener(e->{files.clear();attachments.setText("Скриншоты не выбраны");draft[0]=null;});
        send.addActionListener(e->{
            String t=title.getText().strip(),d=description.getText().strip(),c=CATEGORIES[category.getSelectedIndex()];
            if(t.length()<4||t.length()>120||d.length()<10||d.length()>5000){
                notice.setText("Название 4–120 символов, описание 10–5000 символов.");return;
            }
            String signature=t+"\n"+d+"\n"+c;
            if(!signature.equals(draft[0])){draft[0]=signature;draft[1]=UUID.randomUUID().toString();}
            var body=new JsonObject();body.addProperty("title",t);body.addProperty("description",d);
            body.addProperty("category",c);body.addProperty("op",draft[1]);
            var copy=java.util.List.copyOf(files);
            run(send,()->{
                var index=Library.location().resolve(".frontier/index.json");
                if(!Files.isRegularFile(index))index=Frontier.resources.resolve("index.json");
                String version=Files.isRegularFile(index)?Pack.read(index).get("packVersion").getAsString():"не определена";
                body.addProperty("version",version+" · VoidWatch "+LauncherUpdates.VERSION);
                var images=new JsonArray();
                for(var file:copy){
                    try(var input=Files.newInputStream(file.toPath())){
                        byte[] bytes=input.readNBytes(1_048_577);
                        if(bytes.length>1_048_576)throw new IOException("Скриншот превышает 1 МБ.");
                        images.add(Base64.getEncoder().encodeToString(bytes));
                    }
                }
                body.add("screenshots",images);
                return call("/desktop/feedback/create",body);
            },result->{
                title.setText("");description.setText("");files.clear();draft[0]=null;
                attachments.setText("Скриншоты не выбраны");
                notice.setText("Багрепорт № "+result.get("id").getAsLong()+" отправлен.");
            });
        });
        return panel;
    }

    private JPanel reports(boolean manage){
        var panel=new JPanel(new BorderLayout(8,8));panel.setBorder(Look.pad(10,10));
        var filters=new JPanel(new FlowLayout(FlowLayout.LEFT));panel.add(filters,BorderLayout.NORTH);
        var statusFilter=filter(STATUS_NAMES);var categoryFilter=filter(CATEGORY_NAMES);
        var refresh=Look.button("Обновить",false);var older=Look.button("Более ранние",false);
        filters.add(statusFilter);filters.add(categoryFilter);filters.add(refresh);filters.add(older);
        var rows=new java.util.ArrayList<JsonObject>();
        var model=new DefaultListModel<String>();var list=new JList<>(model);
        var details=new JTextArea();details.setEditable(false);details.setLineWrap(true);details.setWrapStyleWord(true);
        var split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,Look.scroll(list),Look.scroll(details));
        split.setDividerLocation(315);panel.add(split);
        var buttons=new JPanel(new FlowLayout(FlowLayout.LEFT));panel.add(buttons,BorderLayout.SOUTH);
        var picture=Look.button("Скриншоты",false);var review=Look.button("Обработать",false);
        var award=Look.button("Выдать награду",true);
        award.setToolTipText("Доступно для принятого, исправленного или взятого в работу отчёта. Награда выдаётся один раз.");
        buttons.add(picture);if(manage)buttons.add(review);
        if(manage&&canAward)buttons.add(award);
        award.setEnabled(false);
        long[] cursor={0};
        Consumer<Boolean> load=previous->{
            var json=new JsonObject();json.addProperty("manage",manage);
            if(statusFilter.getSelectedIndex()>0)json.addProperty("status",STATUSES[statusFilter.getSelectedIndex()-1]);
            if(categoryFilter.getSelectedIndex()>0)json.addProperty("category",CATEGORIES[categoryFilter.getSelectedIndex()-1]);
            if(previous&&cursor[0]>0)json.addProperty("before",cursor[0]);
            run(refresh,()->call("/desktop/feedback/list",json),result->{
                rows.clear();model.clear();details.setText("");
                for(var entry:result.getAsJsonArray("reports")){
                    var report=entry.getAsJsonObject();rows.add(report);
                    model.addElement("#"+report.get("id").getAsLong()+" · "+report.get("title").getAsString()+" · "+label(report,"status",STATUSES,STATUS_NAMES));
                }
                cursor[0]=rows.isEmpty()?0:rows.getLast().get("id").getAsLong();
                older.setEnabled(rows.size()==50);
                if(!rows.isEmpty())list.setSelectedIndex(0);
            });
        };
        panel.putClientProperty("initialLoad",(Runnable)()->load.accept(false));
        older.setEnabled(false);
        older.addActionListener(e->load.accept(true));refresh.addActionListener(e->load.accept(false));
        list.addListSelectionListener(e->{
            int i=list.getSelectedIndex();
            award.setEnabled(false);
            if(i<0||i>=rows.size())return;
            var r=rows.get(i);
            award.setEnabled(r.get("reward").getAsInt()==0&&java.util.Set.of("accepted","working","fixed").contains(r.get("status").getAsString()));
            details.setText(r.get("nickname").getAsString()+" · "+date(r,"created")+"\n"+r.get("version").getAsString()+"\n"
                +label(r,"category",CATEGORIES,CATEGORY_NAMES)+" · "+label(r,"status",STATUSES,STATUS_NAMES)+"\n\n"
                +r.get("description").getAsString()+"\n\n"+r.get("note").getAsString()
                +(manage&&r.get("reward").getAsInt()>0?"\nНаграда выдана: "+r.get("reward").getAsInt()+" мон.":""));
            details.setCaretPosition(0);
        });
        picture.addActionListener(e->{
            int i=list.getSelectedIndex();if(i<0)return;
            var r=rows.get(i);int count=r.get("screenshots").getAsInt();
            if(count==0){notice.setText("К этому отчёту нет скриншотов.");return;}
            var numbers=java.util.stream.IntStream.rangeClosed(1,count).boxed().toArray(Integer[]::new);
            var choice=(Integer)JOptionPane.showInputDialog(dialog,"Номер скриншота","Вложения",JOptionPane.PLAIN_MESSAGE,null,numbers,numbers[0]);
            if(choice==null)return;
            var json=new JsonObject();json.add("id",r.get("id"));json.addProperty("pos",choice-1);
            run(picture,()->call("/desktop/feedback/screenshot",json),result->{
                var icon=new ImageIcon(Base64.getDecoder().decode(result.get("image").getAsString()));
                double factor=Math.min(1,Math.min(900.0/icon.getIconWidth(),600.0/icon.getIconHeight()));
                var image=icon.getImage().getScaledInstance((int)(icon.getIconWidth()*factor),(int)(icon.getIconHeight()*factor),Image.SCALE_SMOOTH);
                JOptionPane.showMessageDialog(dialog,new JLabel(new ImageIcon(image)),"Скриншот",JOptionPane.PLAIN_MESSAGE);
            });
        });
        award.addActionListener(e->{
            int i=list.getSelectedIndex();if(i<0)return;
            var r=rows.get(i);
            var input=new JTextField(8);
            if(JOptionPane.showConfirmDialog(dialog,Look.field("Количество монет",input),
                "Награда за подтверждённый багрепорт",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            String value=input.getText().strip();
            if(!value.matches("[0-9]{1,5}")||Integer.parseInt(value)<1||Integer.parseInt(value)>10000){
                notice.setText("Укажите от 1 до 10 000 монет.");return;
            }
            var json=new JsonObject();json.add("id",r.get("id"));json.add("expected",r.get("status"));
            json.add("status",r.get("status"));json.add("note",r.get("note"));json.addProperty("reward",Integer.parseInt(value));
            run(award,()->call("/desktop/feedback/moderate",json),result->load.accept(false));
        });
        review.addActionListener(e->{
            int i=list.getSelectedIndex();if(i<0)return;
            var r=rows.get(i);var fields=column();var status=new JComboBox<>(STATUS_NAMES);
            status.setSelectedIndex(java.util.Arrays.asList(STATUSES).indexOf(r.get("status").getAsString()));
            var note=new JTextField(r.get("note").getAsString(),30);
            fields.add(status);
            fields.add(Look.field("Комментарий игроку",note));
            if(JOptionPane.showConfirmDialog(dialog,fields,"Обработка",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            var json=new JsonObject();json.add("id",r.get("id"));json.add("expected",r.get("status"));
            json.addProperty("status",STATUSES[status.getSelectedIndex()]);
            json.addProperty("note",note.getText());
            run(review,()->call("/desktop/feedback/moderate",json),result->load.accept(false));
        });
        return panel;
    }

    private JPanel coins(){
        var panel=column();var balance=new JLabel(" ");
        var history=new JTextArea(14,48);history.setEditable(false);
        var promo=new JTextField();var redeem=Look.button("Активировать",false);var refresh=Look.button("Обновить",false);
        var older=Look.button("Более ранние",false);
        panel.add(balance);panel.add(Look.scroll(history));panel.add(refresh);panel.add(older);panel.add(Look.field("Промокод",promo));panel.add(redeem);
        long[] cursor={0};
        Consumer<Boolean> load=previous->{
            var query=new JsonObject();
            if(previous&&cursor[0]>0)query.addProperty("before",cursor[0]);
            run(refresh,()->call("/desktop/coins/history",query),data->{
                balance.setText("Баланс: "+data.get("balance").getAsLong()+" · До следующей монеты: "
                    +(3600-data.get("active_seconds").getAsInt()+59)/60+" мин");
                var text=new StringBuilder();var operations=data.getAsJsonArray("operations");
                for(var entry:operations){
                    var row=entry.getAsJsonObject();
                    String source=switch(row.get("source").getAsString()){
                        case "activity"->"Игровое время";case "advancement"->"Достижение";
                        case "cosmetic"->"Покупка косметики";case "bug_report"->"Багрепорт";case "staff"->"Награда администрации";case "promo"->"Промокод";
                        default->row.get("source").getAsString();
                    };
                    text.append(date(row,"created")).append("   ").append(String.format("%+d",row.get("amount").getAsInt()))
                        .append("   ").append(source).append("  ").append(row.get("note").getAsString()).append('\n');
                    cursor[0]=row.get("id").getAsLong();
                }
                older.setEnabled(operations.size()==100);
                history.setText(text.toString());history.setCaretPosition(0);
            });
        };
        panel.putClientProperty("initialLoad",(Runnable)()->load.accept(false));
        older.setEnabled(false);
        older.addActionListener(e->load.accept(true));refresh.addActionListener(e->load.accept(false));
        redeem.addActionListener(e->{
            var data=new JsonObject();data.addProperty("code",promo.getText().strip());
            run(redeem,()->call("/desktop/coins/promo/redeem",data),result->{promo.setText("");load.accept(false);});
        });
        return panel;
    }

    private JPanel staffCoins(){
        var panel=column();var user=new JTextField();var note=new JTextField();
        var value=new JSpinner(new SpinnerNumberModel(1,1,10000,1));
        var grant=Look.button("Начислить монеты",false);
        panel.add(Look.field("Ник получателя",user));panel.add(Look.field("Причина начисления",note));
        panel.add(new JLabel("Сумма"));panel.add(value);panel.add(grant);
        var promoAmount=new JSpinner(new SpinnerNumberModel(1,1,10000,1));
        var hours=new JSpinner(new SpinnerNumberModel(24,1,8760,1));
        var uses=new JSpinner(new SpinnerNumberModel(1,1,10000,1));
        var create=Look.button("Создать промокод",false);var output=new JTextField();output.setEditable(false);
        panel.add(Box.createVerticalStrut(18));panel.add(new JLabel("Награда за промокод"));panel.add(promoAmount);
        panel.add(new JLabel("Срок в часах"));panel.add(hours);panel.add(new JLabel("Число активаций"));panel.add(uses);
        panel.add(create);panel.add(output);
        String[] attempt={null,null};
        grant.addActionListener(e->{
            var data=new JsonObject();data.addProperty("name",user.getText().strip());data.addProperty("note",note.getText().strip());
            data.addProperty("amount",(Integer)value.getValue());
            String key=data.toString();
            if(!key.equals(attempt[0])){attempt[0]=key;attempt[1]=UUID.randomUUID().toString();}
            data.addProperty("op",attempt[1]);
            run(grant,()->call("/desktop/coins/grant",data),result->{attempt[0]=null;note.setText("");notice.setText("Монеты начислены.");});
        });
        create.addActionListener(e->{
            var data=new JsonObject();data.addProperty("amount",(Integer)promoAmount.getValue());
            data.addProperty("hours",(Integer)hours.getValue());data.addProperty("uses",(Integer)uses.getValue());
            run(create,()->call("/desktop/coins/promo/create",data),result->output.setText(result.get("code").getAsString()));
        });
        return panel;
    }

    private static JComboBox<String> filter(String[] labels){
        var values=new String[labels.length+1];values[0]="Все";System.arraycopy(labels,0,values,1,labels.length);
        return new JComboBox<>(values);
    }
    private static String label(JsonObject row,String field,String[] keys,String[] names){
        String value=row.get(field).getAsString();int i=java.util.Arrays.asList(keys).indexOf(value);
        return i<0?value:names[i];
    }
    private static String date(JsonObject row,String key){
        return Instant.ofEpochSecond(row.get(key).getAsLong()).atZone(ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
    }
}
