import com.google.gson.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.plaf.basic.BasicSliderUI;

final class Wardrobe extends JDialog {
    record Sample(String id,String name,String slot){}
    static final Sample[] SAMPLES={
        new Sample("hood","Дорожный капюшон","hat"),new Sample("mushroom","Грибная шляпа","hat"),new Sample("top_hat","Цилиндр","hat"),
        new Sample("cape_1","Янтарный плащ","cape"),new Sample("cape_2","Бирюзовый плащ","cape"),
        new Sample("cape_3","Плащ ночного неба","cape"),new Sample("cape_4","Алый плащ","cape")
    };
    final Map<String,BufferedImage> artwork=new HashMap<>();
    final Map<String,String> fitting=new HashMap<>();
    final JPanel rows=Look.clear(new GridLayout(0,1,0,6)),tabs=Look.clear(new GridLayout(2,3,5,4));
    final JLabel note=Look.label("Загрузка гардероба…",13,Look.PAPER,false);
    final JButton promo=Look.button("Промокод",false);
    final JLabel balance=Look.label("Монеты: загрузка…",14,Look.GOLD,true);
    final Avatar avatar=new Avatar();
    final Runnable refresh;
    JsonObject state;
    boolean busy,store;
    String category="skin",skin="";
    BufferedImage steve;

    Wardrobe(JFrame owner,Runnable refresh){
        super(owner,"Гардероб WoidWatch",true);
        this.refresh=refresh;
        for(var item:SAMPLES)artwork.put(item.id(),Look.art("wardrobe/"+item.id()+".png"));
        var scene=new Look.Scene();scene.setBorder(Look.pad(18,20));setContentPane(scene);
        var header=Look.clear(new BorderLayout(8,7));scene.add(header,BorderLayout.NORTH);
        header.add(Look.label("Гардероб",27,Look.PAPER,true),BorderLayout.WEST);
        var mode=Look.clear(new FlowLayout(FlowLayout.RIGHT,6,0));header.add(mode,BorderLayout.EAST);
        var inventory=Look.button("Примерочная",false);inventory.setForeground(Look.MINT);var shop=Look.button("Магазин",false);
        promo.addActionListener(e->{
            String value=JOptionPane.showInputDialog(this,"Введите промокод","Активация промокода",JOptionPane.PLAIN_MESSAGE);
            if(value==null)return;
            if(!value.strip().matches("[A-Za-z0-9_-]{24}")){
                note.setText("Проверьте код. В нём должно быть 24 символа.");return;
            }
            coins(promo,value.strip());
        });
        balance.setOpaque(true);balance.setBackground(new Color(53,42,22));
        balance.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Look.GOLD),Look.pad(10,12)));
        mode.add(balance);mode.add(promo);mode.add(inventory);mode.add(shop);
        inventory.addActionListener(e->{store=false;category="skin";inventory.setForeground(Look.MINT);shop.setForeground(Look.PAPER);draw();});
        shop.addActionListener(e->{store=true;category="hat";inventory.setForeground(Look.PAPER);shop.setForeground(Look.MINT);draw();coins(promo,null);});

        var body=Look.clear(new GridLayout(1,2,16,0));body.setBorder(Look.pad(14,0));scene.add(body);
        var stage=glass(new BorderLayout(4,8),195);stage.add(Look.label("ВИД ПЕРСОНАЖА",12,Look.MINT,true),BorderLayout.NORTH);
        avatar.studio=true;avatar.follow=false;stage.add(avatar);
        var sliders=Look.clear(new GridLayout(0,1,0,2));
        var rotation=new JSlider(-180,180,22);
        avatar.turn=Math.toRadians(rotation.getValue());
        avatar.setTurn(avatar.turn);
        var scale=new JSlider(70,125,100);
        sliders.add(slider("Поворот",rotation,n->avatar.setTurn(avatar.turn+Math.IEEEremainder(Math.toRadians(n)-avatar.turn,2*Math.PI))));
        sliders.add(slider("Масштаб",scale,n->avatar.setZoom(n/100.)));
        var turnDrag=new java.awt.event.MouseAdapter(){
            private int lastX;
            private double angle;
            private boolean dragging;
            @Override public void mousePressed(java.awt.event.MouseEvent event){
                if(!SwingUtilities.isLeftMouseButton(event))return;
                dragging=true;
                lastX=event.getX();
                angle=Math.toDegrees(avatar.turn);
                avatar.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            }
            @Override public void mouseDragged(java.awt.event.MouseEvent event){
                if(!dragging)return;
                angle+=(event.getX()-lastX)*.75;
                lastX=event.getX();
                rotation.setValue((int)Math.round(Math.IEEEremainder(angle,360)));
                avatar.setTurn(Math.toRadians(angle));
            }
            @Override public void mouseReleased(java.awt.event.MouseEvent event){
                dragging=false;
                avatar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            }
        };
        avatar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        avatar.setToolTipText("Перетащите модель для поворота. Колёсико меняет масштаб.");
        avatar.addMouseListener(turnDrag);
        avatar.addMouseMotionListener(turnDrag);
        avatar.addMouseWheelListener(e->{
            scale.setValue(scale.getValue()-(int)Math.round(e.getPreciseWheelRotation()*5));
            e.consume();
        });
        stage.add(sliders,BorderLayout.SOUTH);body.add(stage);
        var catalog=glass(new BorderLayout(4,8),226);body.add(catalog);catalog.add(tabs,BorderLayout.NORTH);
        var list=Look.clear(new BorderLayout());list.add(rows,BorderLayout.NORTH);
        var scroll=Look.scroll(list);scroll.setOpaque(false);scroll.getViewport().setOpaque(false);scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        smoothScroll(scroll);
        catalog.add(scroll);
        var footer=glass(new BorderLayout(7,8),236);scene.add(footer,BorderLayout.SOUTH);footer.add(note,BorderLayout.NORTH);
        var actions=Look.clear(new FlowLayout(FlowLayout.RIGHT,6,0));footer.add(actions,BorderLayout.EAST);
        var reset=Look.button("Отменить",false);var save=Look.button("Сохранить образ",true);
        actions.add(reset);actions.add(save);
        reset.addActionListener(e->{if(state!=null&&!busy){restore();draw();note.setText("Восстановлен сохранённый образ.");}});
        save.addActionListener(e->save());
        setSize(1000,690);setMinimumSize(new Dimension(850,600));setLocationRelativeTo(owner);
        send(new JsonObject(),true);coins(promo,null);setVisible(true);
    }

    static JPanel glass(LayoutManager layout,int alpha){
        var panel=new JPanel(layout){
            protected void paintComponent(Graphics graphics){
                var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(12,29,34,alpha));g.fillRoundRect(0,0,getWidth(),getHeight(),16,16);
                g.setColor(new Color(167,221,202,65));g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,16,16);g.dispose();
            }
        };panel.setOpaque(false);panel.setBorder(Look.pad(13,14));return panel;
    }

    static void smoothScroll(JScrollPane pane){
        pane.setWheelScrollingEnabled(false);
        var bar=pane.getVerticalScrollBar();
        double[] target={0};
        var timer=new javax.swing.Timer(16,null);
        timer.addActionListener(e->{
            if(!pane.isShowing()){timer.stop();return;}
            int current=bar.getValue();
            int end=(int)Math.round(Math.clamp(target[0],bar.getMinimum(),bar.getMaximum()-bar.getVisibleAmount()));
            int step=(int)Math.round((end-current)*.24);
            if(step==0){bar.setValue(end);timer.stop();}else bar.setValue(current+step);
        });
        pane.addMouseWheelListener(e->{
            if(!timer.isRunning())target[0]=bar.getValue();
            target[0]=Math.clamp(target[0]+e.getPreciseWheelRotation()*52,
                bar.getMinimum(),bar.getMaximum()-bar.getVisibleAmount());
            timer.start();e.consume();
        });
        bar.addMouseListener(new java.awt.event.MouseAdapter(){
            @Override public void mousePressed(java.awt.event.MouseEvent event){timer.stop();}
        });
    }

    JPanel slider(String label,JSlider input,java.util.function.IntConsumer change){
        var row=Look.clear(new BorderLayout(8,0));row.add(Look.label(label,12,Look.MUTED,true),BorderLayout.WEST);
        input.setOpaque(false);input.getAccessibleContext().setAccessibleName(label);
        var reading=Look.label(Integer.toString(input.getValue()),12,Look.PAPER,false);reading.setPreferredSize(new Dimension(30,20));
        input.setUI(new BasicSliderUI(input){
            public void paintTrack(Graphics gr){var g=(Graphics2D)gr.create();int y=trackRect.y+trackRect.height/2-2;
                g.setColor(Look.EDGE);g.fillRoundRect(trackRect.x,y,trackRect.width,4,4,4);g.setColor(Look.MINT);
                g.fillRoundRect(trackRect.x,y,thumbRect.x+thumbRect.width/2-trackRect.x,4,4,4);g.dispose();}
            public void paintThumb(Graphics gr){var g=(Graphics2D)gr.create();g.setColor(slider.hasFocus()?Look.GOLD:Look.MINT);
                g.fillOval(thumbRect.x+3,thumbRect.y+4,thumbRect.width-6,thumbRect.height-8);g.dispose();}
        });
        input.addChangeListener(e->{reading.setText(Integer.toString(input.getValue()));change.accept(input.getValue());});row.add(input);row.add(reading,BorderLayout.EAST);return row;
    }

    private void coins(JButton promo,String code){
        if(!promo.isEnabled())return;
        promo.setEnabled(false);
        if(code==null)balance.setText("Монеты: загрузка…");
        new SwingWorker<Long,Void>(){
            protected Long doInBackground()throws Exception{
                boolean test=AccountPanel.test();
                String token=AccountPanel.token(test);
                if(token==null)throw new IOException("Войдите в WoidWatch.");
                if(code!=null){
                    var data=new JsonObject();data.addProperty("code",code);
                    if(AccountPanel.api(test,"/desktop/coins/promo/redeem",data,token)==null)throw new IOException("Войдите в WoidWatch.");
                }
                var history=AccountPanel.api(test,"/desktop/coins/history",new JsonObject(),token);
                if(history==null||!history.has("balance")||!history.get("balance").isJsonPrimitive()
                    ||!history.getAsJsonPrimitive("balance").isNumber())
                    throw new IOException("Сервис не подтвердил баланс.");
                return history.get("balance").getAsBigDecimal().longValueExact();
            }
            protected void done(){
                promo.setEnabled(true);
                try{
                    balance.setText("Монеты: "+get());
                    if(code!=null)note.setText("Промокод активирован. Монеты зачислены.");
                }catch(Exception error){
                    if(code==null)balance.setText("Баланс недоступен");
                    else note.setText("Не удалось активировать промокод. Проверьте код и срок действия.");
                }
            }
        }.execute();
    }

    void send(JsonObject body,boolean replaceDraft){
        if(busy)return;busy=true;note.setText("Синхронизация с аккаунтом…");
        new SwingWorker<JsonObject,Void>(){
            protected JsonObject doInBackground()throws Exception{
                if(steve==null)try(var jar=new java.util.zip.ZipFile(Frontier.mc().resolve("versions/1.21.1/1.21.1.jar").toFile())){
                    try(var in=jar.getInputStream(jar.getEntry("assets/minecraft/textures/entity/player/wide/steve.png"))){steve=ImageIO.read(in);}
                }catch(Exception ignored){}
                boolean test=AccountPanel.test();var result=AccountPanel.api(test,"/desktop/wardrobe",body,AccountPanel.token(test));
                if(result==null)throw new IOException("Войдите в аккаунт WoidWatch.");return result;
            }
            protected void done(){busy=false;try{
                state=get();if(replaceDraft)restore();draw();
                if(body.has("op")&&body.get("op").getAsString().equals("buy"))coins(promo,null);
                note.setText(body.size()==0?"Выберите вещь, чтобы примерить её.":replaceDraft?"Образ синхронизирован.":"Предмет добавлен в инвентарь.");
                if(replaceDraft&&body.size()>0)refresh.run();
            }catch(Exception ex){note.setText(ex.getCause()==null?ex.getMessage():ex.getCause().getMessage());draw();}}
        }.execute();
    }

    void restore(){fitting.clear();for(String slot:java.util.List.of("title","accessory","hat","cape"))if(state.has(slot))fitting.put(slot,state.get(slot).getAsString());skin=state.get("skin").getAsString();}
    boolean owned(String id){return id.isEmpty()||state.getAsJsonArray("owned").contains(new JsonPrimitive(id));}
    String selected(String slot){return fitting.getOrDefault(slot,"");}
    String name(String id){
        for(var sample:SAMPLES)if(sample.id().equals(id))return sample.name();
        var item=state.getAsJsonObject("catalog").get(id);return item==null?"":item.getAsJsonArray().get(1).getAsString();
    }
    void preview(){
        avatar.skin=steve;
        if(!skin.isEmpty())try{avatar.skin=ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(skin)));}catch(IOException ignored){}
        avatar.hat=selected("hat");avatar.cape=artwork.get(selected("cape"));avatar.pin=selected("accessory");avatar.title=name(selected("title"));avatar.repaint();
    }
    void draw(){
        tabs.removeAll();rows.removeAll();
        var sections=new LinkedHashMap<String,String>();
        if(!store)sections.put("skin","Скин");sections.put("hat","Шапки");sections.put("cape","Плащи");
        sections.put("accessory","Броши");sections.put("title","Титулы");if(!store)sections.put("sets","Комплекты");
        sections.forEach((id,label)->{
            var tab=Look.button(label,category.equals(id));tab.setFont(Look.font(11,true));tab.setBorder(Look.pad(6,7));tabs.add(tab);
            tab.addActionListener(e->{category=id;draw();});
        });
        rows.setLayout(new GridLayout(0,java.util.Set.of("skin","sets").contains(category)?1:2,8,8));
        if(state!=null){
            preview();
            switch(category){
                case "skin" -> skinRows();
                case "sets" -> {for(String i:java.util.List.of("1","2")){
                    addAction("Записать сохранённый образ в комплект "+i,()->{if(savable()&&!dirty())send(request("save",i),true);else if(dirty())note.setText("Сначала сохраните изменения образа.");});
                    if(state.getAsJsonArray("sets").contains(new JsonPrimitive(i)))addAction("Надеть комплект "+i,()->send(request("load",i),true));
                }}
                default -> {
                    addAction("Снять предмет",()->select(""));
                    for(var item:SAMPLES)if(item.slot().equals(category)&&!state.getAsJsonObject("catalog").has(item.id()))tile(item.id(),true);
                    for(var entry:state.getAsJsonObject("catalog").entrySet())if(entry.getValue().getAsJsonArray().get(0).getAsString().equals(category))tile(entry.getKey(),false);
                }
            }
        }
        tabs.revalidate();rows.revalidate();tabs.repaint();rows.repaint();
    }

    void tile(String id,boolean sample){
        var row=glass(new BorderLayout(0,6),180);rows.add(row);
        var item=Look.toggle(name(id),selected(category).equals(id));item.setOpaque(false);item.setForeground(Look.PAPER);item.setFont(Look.font(13,true));row.add(item,BorderLayout.CENTER);
        item.addActionListener(e->select(item.isSelected()?id:""));
        var icon=artwork.get(id);
        if(icon!=null){
            int scale=Math.max(icon.getWidth(),icon.getHeight());
            row.add(new JLabel(new ImageIcon(icon.getScaledInstance(Math.max(1,60*icon.getWidth()/scale),Math.max(1,60*icon.getHeight()/scale),Image.SCALE_FAST))),BorderLayout.NORTH);
        }
        if(store&&!sample&&!owned(id)){
            var prices=state.getAsJsonObject("prices");
            int price=prices!=null&&prices.has(id)?prices.get(id).getAsInt():0;
            var get=Look.button(price==0?"Получить":"Купить · "+price+" мон.",false);
            row.add(get,BorderLayout.SOUTH);
            get.addActionListener(e->{
                var body=request(price==0?"claim":"buy",id);
                if(price>0)body.addProperty("price",price);
                send(body,false);
            });
        }else row.add(Look.label(sample?"Образец":owned(id)?"В наличии":"В магазине",11,Look.MUTED,false),BorderLayout.SOUTH);
    }
    void select(String id){if(busy)return;fitting.put(category,id);draw();
        if(!id.isEmpty()&&!owned(id))note.setText("Примерка · "+name(id)+" пока недоступен для сохранения.");
        else note.setText("Образ изменён. Сохраните его, чтобы применить.");}
    void skinRows(){
        addAction("Загрузить скин · PNG 64 × 64",()->{
            if(busy)return;
            var picker=new JFileChooser();picker.setDialogTitle("Выбор скина Minecraft");
            picker.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Текстуры PNG","png"));
            if(picker.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return;
            try{var image=Avatar.read(picker.getSelectedFile().toPath());if(image==null||image.getHeight()!=64)throw new IOException("Выберите PNG Minecraft 64×64.");
                var out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);skin=Base64.getEncoder().encodeToString(out.toByteArray());
                preview();note.setText("Скин в примерочной. Нажмите «Сохранить образ».");}
            catch(Exception e){note.setText(e.getMessage());}
        });
        addAction("Выбрать Стива",()->{if(!busy){skin="";preview();note.setText("Стив выбран для примерки.");}});
    }
    void addAction(String text,Runnable action){var control=Look.button(text,false);rows.add(control);control.addActionListener(e->action.run());}
    static JsonObject request(String op,String id){var body=new JsonObject();body.addProperty("op",op);body.addProperty("item",id);return body;}
    boolean savable(){
        var missing=fitting.values().stream().filter(id->!owned(id)).map(this::name).toList();
        if(missing.isEmpty())return true;
        note.setText("Нет в инвентаре · "+String.join(", ",missing));return false;
    }
    boolean dirty(){return !skin.equals(state.get("skin").getAsString())||java.util.List.of("title","accessory","hat","cape").stream().anyMatch(slot->!selected(slot).equals(state.has(slot)?state.get(slot).getAsString():""));}
    void save(){if(state==null||busy||!savable())return;
        var body=request("apply","");body.addProperty("skin",skin);
        for(String slot:java.util.List.of("title","accessory"))body.addProperty(slot,selected(slot));
        for(String slot:java.util.List.of("hat","cape"))if(state.has(slot))body.addProperty(slot,selected(slot));
        send(body,true);
    }
}
