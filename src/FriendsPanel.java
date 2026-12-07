import com.google.gson.*;
import java.awt.*;
import java.io.IOException;
import javax.swing.*;

final class FriendsPanel extends JPanel {
    final JPanel shell=Look.clear(new BorderLayout());
    JPanel listPage;
    final JPanel entries=Look.clear(new GridLayout(0,1,0,5));
    final JLabel status=Look.label("Синхронизация…",13,Look.MUTED,false);
    boolean busy;
    JsonObject snapshot;
    int selected;
    final JPanel tabs=Look.clear(new GridLayout(1,5,4,0));
    record Section(String label,String key,String primary,String operation,String secondary,String alternate){}
    static final java.util.List<Section> SECTIONS=java.util.List.of(
        new Section("Друзья","friends","Профиль","profile","Чат","messages"),
        new Section("Входящие","incoming","Принять","accept","Отклонить","decline"),
        new Section("Исходящие","outgoing","Отменить","cancel",null,null),
        new Section("Блокировки","blocked","Разблокировать","unblock",null,null), new Section("В игру","invites","Позже","dismiss",null,null));

    FriendsPanel(JFrame owner){
        this();
        var dialog=new JDialog(owner,"Друзья VoidWatch",true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(this);
        dialog.setSize(710,645);
        dialog.setMinimumSize(new Dimension(620,435));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    FriendsPanel(){
        super(new BorderLayout());
        var scene=new Look.Scene();scene.setBorder(Look.pad(19,20));add(scene);
        var panel=Wardrobe.glass(new BorderLayout(0,12),235);listPage=panel;shell.add(panel);scene.add(shell);
        var header=Look.clear(new BorderLayout(0,8));panel.add(header,BorderLayout.NORTH);
        header.add(Look.label("Друзья",27,Look.PAPER,true),BorderLayout.NORTH);
        var nick=new JTextField(16);var find=Look.clear(new BorderLayout(8,0));header.add(find);find.add(Look.field("Ник VoidWatch",nick));
        var actions=Look.clear(new FlowLayout(FlowLayout.LEFT,5,0));find.add(actions,BorderLayout.EAST);
        button(actions,"Отправить заявку",true,()->send("request",nick.getText().strip()));
        button(actions,"Обновить",false,()->send("view",""));
        var list=Look.clear(new BorderLayout());list.add(entries,BorderLayout.NORTH);
        var content=Look.clear(new BorderLayout(0,9));content.add(tabs,BorderLayout.NORTH);panel.add(content);
        var scroll=Look.scroll(list);scroll.setOpaque(false);scroll.getViewport().setOpaque(false);scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);content.add(scroll);
        panel.add(status,BorderLayout.SOUTH);
        final var watch=new Timer(9000,e->{
            var window=SwingUtilities.getWindowAncestor(this);
            if(window!=null&&window.isActive()&&listPage.isShowing()&&!busy)send("poll","");
        });
        addHierarchyListener(e->{
            if((e.getChangeFlags()&java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0){
                if(isShowing())watch.start();else watch.stop();
            }
        });
        send("view","");
    }

    void openConversation(String name){
        var page=Wardrobe.glass(new BorderLayout(13,0),235);
        var sidebar=Look.clear(new BorderLayout(0,8));
        sidebar.setPreferredSize(new Dimension(165,250));
        sidebar.add(Look.label("Переписки",19,Look.PAPER,true),BorderLayout.NORTH);
        var dialogs=Look.clear(new GridLayout(0,1,0,4));
        var wrap=Look.clear(new BorderLayout());wrap.add(dialogs,BorderLayout.NORTH);
        var scroller=Look.scroll(wrap);scroller.setOpaque(false);scroller.getViewport().setOpaque(false);scroller.setBorder(null);
        sidebar.add(scroller);
        Runnable redraw=()->{
            dialogs.removeAll();
            if(snapshot!=null)for(var value:snapshot.getAsJsonArray("friends")){
                String friend=value.getAsString();int unread=unread(friend);
                button(dialogs,friend+(unread>0?" · "+(unread>99?"99+":unread):""),friend.equals(name),
                    ()->{if(!friend.equals(name))openConversation(friend);});
            }
            dialogs.revalidate();dialogs.repaint();
        };
        redraw.run();
        page.add(sidebar,BorderLayout.WEST);
        page.add(Conversation.page(name,()->{display(listPage);send("view","");},
            state->{snapshot=state;redraw.run();draw();}));
        display(page);
    }

    private void display(JPanel page){
        shell.removeAll();shell.add(page);shell.revalidate();shell.repaint();
    }

    void button(JPanel row,String caption,boolean main,Runnable action){
        var b=Look.button(caption,main);row.add(b);b.addActionListener(e->action.run());
    }

    void send(String op,String target){
        if(busy)return;
        boolean silently=op.equals("poll");
        String operation=silently?"view":op;
        if(!operation.equals("view")&&!target.matches("[A-Za-z0-9_]{3,16}")){
            status.setText("Введите ник VoidWatch из 3–16 символов.");return;
        }
        busy=true;if(!silently)status.setText("Синхронизация…");
        new SwingWorker<JsonObject,Void>(){
            protected JsonObject doInBackground()throws Exception{
                boolean test=AccountPanel.test();var body=new JsonObject();body.addProperty("op",operation);body.addProperty("target",target);
                var result=AccountPanel.api(test,"/desktop/social",body,AccountPanel.token(test));
                if(result==null)throw new IOException("Войдите в аккаунт VoidWatch.");return result;
            }
            protected void done(){
                busy=false;
                try{var fresh=get();if(!fresh.equals(snapshot)){snapshot=fresh;draw();}if(!silently)status.setText(switch(op){case "request"->"Заявка отправлена, если вы ещё не друзья.";case "invite"->"Приглашение на Фронтир отправлено.";case "revoke"->"Приглашение отозвано.";case "remove"->"Друг удалён.";case "block"->"Игрок заблокирован.";case "accept"->"Заявка принята.";default->"Список обновлён.";});}
                catch(Exception e){if(!silently)status.setText(e.getCause()==null?e.getMessage():e.getCause().getMessage());}
            }
        }.execute();
    }

    void draw(){
        entries.removeAll();
        tabs.removeAll();
        for(int i=0;i<SECTIONS.size();i++){
            int index=i;var tab=SECTIONS.get(i);int count=tab.key().equals("friends")?unreadTotal():snapshot.getAsJsonArray(tab.key()).size();
            button(tabs,tab.label()+(count==0?"":" · "+count),selected==i,()->{selected=index;draw();});
        }
        var tab=SECTIONS.get(selected);
        section(tab.label(),tab.key(),tab.primary(),tab.operation(),tab.secondary(),tab.alternate());
        if(entries.getComponentCount()==0)entries.add(Look.label(selected==0?"Добавьте друга по нику WoidWatch.":"В этой вкладке пока пусто.",14,Look.MUTED,false));
        tabs.revalidate();tabs.repaint();
        entries.revalidate();entries.repaint();
    }

    void section(String label,String key,String primary,String first,String secondary,String second){
        var values=snapshot.getAsJsonArray(key);if(values.isEmpty())return;
        for(var entry:values){
            String name=entry.getAsString();
            var row=Wardrobe.glass(new BorderLayout(6,0),140);entries.add(row);
            var person=Look.clear(new FlowLayout(FlowLayout.LEFT,6,9));
            person.add(Look.label(name,14,Look.PAPER,true));
            if(key.equals("friends")&&contains("launcherOnline",name))
                person.add(Look.label("Лаунчер открыт",12,Look.MINT,false));
            row.add(person,BorderLayout.WEST);
            var actions=Look.clear(new FlowLayout(FlowLayout.RIGHT,6,0));row.add(actions,BorderLayout.EAST);
            if(key.equals("friends")){
                button(actions,"Профиль",false,()->openProfile(name));
                int count=unread(name);button(actions,"Чат"+(count>0?" · "+(count>99?"99+":count):""),true,()->openConversation(name));
            }else{
                button(actions,primary,false,()->send(first,name));
                if(secondary!=null)button(actions,secondary,false,()->send(second,name));
            }
        }
    }

    void openProfile(String name){
        var page=Wardrobe.glass(new BorderLayout(0,14),235);
        var heading=Look.clear(new BorderLayout(12,0));
        button(heading,"К друзьям",false,()->display(listPage),BorderLayout.WEST);
        heading.add(Look.label("Профиль друга",25,Look.PAPER,true),BorderLayout.CENTER);
        page.add(heading,BorderLayout.NORTH);
        var card=Look.clear(new BorderLayout(16,0));
        card.setBorder(Look.pad(12,14));
        var icon=new FriendHead(name);
        card.add(icon,BorderLayout.WEST);
        var identity=Look.clear(new GridLayout(0,1,0,4));
        identity.add(Look.label(name,22,Look.PAPER,true));
        identity.add(Look.label("Друг в VoidWatch",14,Look.MUTED,false));
        card.add(identity);
        var body=Look.clear(new BorderLayout());body.add(card,BorderLayout.NORTH);page.add(body);
        var options=Look.clear(new GridLayout(0,2,7,7));
        button(options,"Открыть чат",true,()->openConversation(name));
        boolean invited=contains("sent",name);
        button(options,invited?"Отозвать приглашение":"Позвать на Фронтир",false,
            ()->{display(listPage);send(invited?"revoke":"invite",name);});
        button(options,"Удалить из друзей",false,()->confirmProfileAction(name,"Удалить "+name+" из друзей?","remove"));
        button(options,"Заблокировать",false,()->confirmProfileAction(name,"Заблокировать "+name+"? Дружба и приглашения будут удалены.","block"));
        page.add(options,BorderLayout.SOUTH);
        display(page);
        icon.load();
    }

    private int unread(String name){
        if(snapshot==null||!snapshot.has("unread"))return 0;
        var counts=snapshot.getAsJsonObject("unread");
        return counts.has(name)?counts.get(name).getAsInt():0;
    }

    private int unreadTotal(){
        if(snapshot==null||!snapshot.has("unread"))return 0;
        return snapshot.getAsJsonObject("unread").entrySet().stream().mapToInt(e->e.getValue().getAsInt()).sum();
    }

    private boolean contains(String key,String name){
        if(snapshot!=null && snapshot.has(key))for(var value:snapshot.getAsJsonArray(key))
            if(name.equals(value.getAsString()))return true;
        return false;
    }

    private void confirmProfileAction(String name,String question,String op){
        if(JOptionPane.showConfirmDialog(this,question,"Подтверждение",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){
            display(listPage);send(op,name);
        }
    }

    private void button(JPanel group,String caption,boolean main,Runnable action,String location){
        var b=Look.button(caption,main);group.add(b,location);b.addActionListener(e->action.run());
    }

    static final class FriendHead extends JComponent {
        final String name;
        java.awt.image.BufferedImage skin;
        FriendHead(String name){
            this.name=name;setPreferredSize(new Dimension(64,64));
            getAccessibleContextSafe();
        }
        private void getAccessibleContextSafe(){
            setToolTipText("Скин игрока "+name);
        }
        void load(){
            new SwingWorker<java.awt.image.BufferedImage,Void>(){
                protected java.awt.image.BufferedImage doInBackground()throws Exception{
                    if(!name.matches("[A-Za-z0-9_]{3,16}"))return null;
                    boolean test=AccountPanel.test();String token=AccountPanel.token(test);
                    if(token==null)return null;
                    var record=AccountPanel.api(test,"/wardrobe/player/"+name,null,token);
                    if(record==null||!record.has("skin")||record.get("skin").isJsonNull())return null;
                    String encoded=record.get("skin").getAsString();
                    if(encoded.isEmpty()||encoded.length()>1_398_104)return null;
                    try(var bytes=new java.io.ByteArrayInputStream(java.util.Base64.getDecoder().decode(encoded));
                        var stream=javax.imageio.ImageIO.createImageInputStream(bytes)){
                        if(stream==null)return null;
                        var readers=javax.imageio.ImageIO.getImageReaders(stream);
                        if(!readers.hasNext())return null;
                        var reader=readers.next();
                        try{
                            reader.setInput(stream);
                            int height=reader.getHeight(0);
                            return reader.getFormatName().equalsIgnoreCase("png")&&reader.getWidth(0)==64&&(height==64||height==32)?reader.read(0):null;
                        }finally{reader.dispose();}
                    }
                }
                protected void done(){try{skin=get();repaint();}catch(Exception ignored){}}
            }.execute();
        }
        protected void paintComponent(Graphics g){
            super.paintComponent(g);
            var view=(Graphics2D)g.create();
            try{
                int size=Math.min(getWidth(),getHeight()), x=(getWidth()-size)/2, y=(getHeight()-size)/2;
                view.setColor(new Color(47,62,86));view.fillRoundRect(x,y,size,size,12,12);
                if(skin!=null){
                    view.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                    view.drawImage(skin,x+4,y+4,x+size-4,y+size-4,8,8,16,16,null);
                    view.drawImage(skin,x+4,y+4,x+size-4,y+size-4,40,8,48,16,null);
                }else if(!name.isEmpty()){
                    view.setFont(new Font(Font.SANS_SERIF,Font.BOLD,22));view.setColor(Look.PAPER);
                    String text=name.substring(0,1).toUpperCase(java.util.Locale.ROOT);
                    view.drawString(text,x+(size-view.getFontMetrics().stringWidth(text))/2,y+(size+view.getFontMetrics().getAscent()-view.getFontMetrics().getDescent())/2);
                }
            }finally{view.dispose();}
        }
    }
}
