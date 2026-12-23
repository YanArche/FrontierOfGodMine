import com.google.gson.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.plaf.basic.BasicSliderUI;

final class Wardrobe extends JDialog {
    static final java.util.List<String> LEGACY_SLOTS=java.util.List.of("title","accessory","hat","cape");
    static final java.util.List<String> SLOTS=java.util.List.of("title","accessory","hat","cape","face","torso","hands","legs","feet");
    static JsonObject versioned(JsonObject body){
        var copy=body.deepCopy();copy.addProperty("catalogVersion",2);return copy;
    }
    static boolean modern(JsonObject state){
        return state!=null&&state.has("catalogVersion")&&state.get("catalogVersion").getAsInt()==2;
    }
    static String catalogLabel(JsonObject state){return modern(state)?"каталог v2":"каталог v1";}
    static java.util.List<String> slots(JsonObject state){return modern(state)?SLOTS:LEGACY_SLOTS;}
    static JsonObject apply(String skin,Map<String,String> fitting,JsonObject state){
        var body=request("apply","");body.addProperty("skin",skin);
        for(String slot:slots(state))if(state.has(slot))body.addProperty(slot,fitting.getOrDefault(slot,""));
        return body;
    }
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
    final JLabel balance=Look.label("Монеты: …",14,Look.GOLD,true);
    final Avatar avatar=new Avatar();
    final Runnable refresh;
    @FunctionalInterface interface Gateway {JsonObject request(String path,JsonObject body)throws Exception;}
    final Gateway gateway;
    static JsonObject accountGateway(String path,JsonObject body)throws Exception{
        boolean test=AccountPanel.test();
        return AccountPanel.api(test,path,body,AccountPanel.token(test));
    }
    JsonObject state;
    boolean busy,store;
    String category="skin",skin="";
    BufferedImage steve;

    Wardrobe(JFrame owner,Runnable refresh){
        this(owner,refresh,Wardrobe::accountGateway);
    }

    Wardrobe(JFrame owner,Runnable refresh,Gateway gateway){
        this(owner,refresh,gateway,true);
    }

    Wardrobe(JFrame owner,Runnable refresh,Gateway gateway,boolean show){
        super(owner,"Гардероб WoidWatch · "+LauncherUpdates.VERSION,true);
        this.refresh=refresh;this.gateway=Objects.requireNonNull(gateway);
        for(var item:SAMPLES)artwork.put(item.id(),optionalIcon(item.id()));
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
        var list=new WidthTrackedPanel();list.add(rows,BorderLayout.NORTH);
        list.addComponentListener(new java.awt.event.ComponentAdapter(){@Override public void componentResized(java.awt.event.ComponentEvent e){adaptColumns();}});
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
        send(new JsonObject(),true);coins(promo,null);if(show)setVisible(true);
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
        new SwingWorker<Long,Void>(){
            protected Long doInBackground()throws Exception{
                if(code!=null){
                    var data=new JsonObject();data.addProperty("code",code);
                    if(gateway.request("/desktop/coins/promo/redeem",data)==null)throw new IOException("Войди в WoidWatch.");
                }
                var history=gateway.request("/desktop/coins/history",new JsonObject());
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
                var result=gateway.request("/desktop/wardrobe",versioned(body));
                if(result==null)throw new IOException("Войдите в аккаунт WoidWatch.");return result;
            }
            protected void done(){busy=false;try{
                state=get();setTitle("Гардероб WoidWatch · "+LauncherUpdates.VERSION+" · "+catalogLabel(state));if(replaceDraft)restore();draw();
                if(body.has("op")&&java.util.Set.of("buy","buyBundle","claim").contains(body.get("op").getAsString()))coins(promo,null);
                note.setText(body.size()==0?(modern(state)?"Выберите вещь, чтобы примерить её.":"Сервис вернул старый каталог (v1). Новые вещи пока недоступны."):replaceDraft?"Образ синхронизирован.":"Предмет добавлен в инвентарь.");
                if(replaceDraft&&body.size()>0)refresh.run();
            }catch(Exception ex){note.setText(ex.getCause()==null?ex.getMessage():ex.getCause().getMessage());draw();}}
        }.execute();
    }

    void restore(){fitting.clear();for(String slot:slots(state))if(state.has(slot))fitting.put(slot,state.get(slot).getAsString());skin=state.get("skin").getAsString();}
    boolean owned(String id){return id.isEmpty()||state.getAsJsonArray("owned").contains(new JsonPrimitive(id));}
    String selected(String slot){return fitting.getOrDefault(slot,"");}
    String name(String id){
        var item=state.getAsJsonObject("catalog").get(id);
        if(item!=null)return item.getAsJsonArray().get(1).getAsString();
        for(var sample:SAMPLES)if(sample.id().equals(id))return sample.name();
        return "";
    }
    void preview(){
        avatar.skin=steve;
        if(!skin.isEmpty())try{avatar.skin=ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(skin)));}catch(IOException ignored){}
        avatar.hat=selected("hat");avatar.cape=selected("cape").matches("cape_[1-4]")?artwork.computeIfAbsent(selected("cape"),Wardrobe::optionalIcon):null;avatar.pin=selected("accessory");avatar.title=name(selected("title"));avatar.outfit(selected("face"),selected("torso"),selected("legs"),selected("feet"));avatar.wardrobeExtras(selected("cape"),selected("hands"));avatar.repaint();
    }
    void draw(){
        tabs.removeAll();rows.removeAll();
        var sections=new LinkedHashMap<String,String>();
        if(!store)sections.put("skin","Скин");sections.put("hat","Шапки");sections.put("cape","Плащи");
        sections.put("accessory","Броши");sections.put("title","Титулы");if(!store)sections.put("sets","Образы");
        if(modern(state)){
            sections.put("face","Лицо");
            sections.put("torso","Верх");
            sections.put("hands","\u0420\u0443\u043a\u0438");
            sections.put("legs","Брюки");
            sections.put("feet","Обувь");
            if(state.has("bundles")&&state.getAsJsonObject("bundles").size()>0)sections.put("bundle","Наборы");
        }
        sections.forEach((id,label)->{
            var tab=Look.button(label,category.equals(id));tab.setFont(Look.font(11,true));tab.setBorder(Look.pad(6,7));tabs.add(tab);
            tab.addActionListener(e->{category=id;draw();});
        });
        adaptColumns();
        if(!sections.containsKey(category)){category=store?"hat":"skin";draw();return;}
        if(state!=null){
            preview();
            switch(category){
                case "skin" -> skinRows();
                case "bundle" -> bundleRows();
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

    static final class WidthTrackedPanel extends JPanel implements Scrollable {
        WidthTrackedPanel(){super(new BorderLayout());setOpaque(false);}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 20;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return Math.max(20,r.height-32);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
    }
    void adaptColumns(){
        int width=rows.getParent()==null?0:rows.getParent().getWidth();
        int columns=java.util.Set.of("skin","sets","bundle").contains(category)||width>0&&width<390?1:2;
        if(!(rows.getLayout() instanceof GridLayout g)||g.getColumns()!=columns)rows.setLayout(new GridLayout(0,columns,8,8));
    }
    static String wrap(String text,int width){
        return "<html><div style='width:"+width+"px'>"+
            text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")+"</div></html>";
    }
    void bundleRows(){
        if(!modern(state)||!state.has("bundles"))return;
        state.getAsJsonObject("bundles").entrySet().forEach(entry->{
            var b=entry.getValue().getAsJsonObject();
            String label=b.get("label").getAsString();
            if(b.get("owned").getAsBoolean()){
                addAction(label,()->{if(!busy){
                    b.getAsJsonObject("pieces").entrySet().forEach(p->{if(SLOTS.contains(p.getKey())&&owned(p.getValue().getAsString()))
                        fitting.put(p.getKey(),p.getValue().getAsString());});draw();
                    note.setText("Комплект выбран. Сохрани образ, чтобы применить его.");
                }});
            }else if(store){
                int price=b.get("price").getAsInt();
                addAction(label+" · "+price+" мон.",()->{
                    var body=request("buyBundle",entry.getKey());body.addProperty("price",price);send(body,false);
                });
            }
        });
    }

    static BufferedImage optionalIcon(String key){
        if(!key.matches("[a-z0-9_]+"))return null;
        String path="/art/wardrobe/"+key+".png";
        try(var in=Look.class.getResourceAsStream(path)){return in==null?null:ImageIO.read(in);}
        catch(IOException e){return null;}
    }
    void tile(String id,boolean sample){
        var row=glass(new BorderLayout(0,6),180);rows.add(row);
        var item=Look.toggle(wrap(name(id),132),selected(category).equals(id));item.setToolTipText(name(id));item.setOpaque(false);item.setForeground(Look.PAPER);item.setFont(Look.font(13,true));row.add(item,BorderLayout.CENTER);
        item.addActionListener(e->select(item.isSelected()?id:""));
        var icon=artwork.computeIfAbsent(id,Wardrobe::optionalIcon);
        if(icon!=null){
            int scale=Math.max(icon.getWidth(),icon.getHeight());
            row.add(new JLabel(new ImageIcon(icon.getScaledInstance(Math.max(1,60*icon.getWidth()/scale),Math.max(1,60*icon.getHeight()/scale),Image.SCALE_FAST))),BorderLayout.NORTH);
        }
        if(store&&!sample&&!owned(id)){
            int price=ww.Choice.price(state,id);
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
    void addAction(String text,Runnable action){var control=Look.button(wrap(text,category.equals("bundle")?260:category.equals("skin")||category.equals("sets")?250:132),false);control.setToolTipText(text);rows.add(control);control.addActionListener(e->action.run());}
    static JsonObject request(String op,String id){var body=new JsonObject();body.addProperty("op",op);body.addProperty("item",id);return body;}
    boolean savable(){
        var missing=fitting.values().stream().filter(id->!owned(id)).map(this::name).toList();
        if(missing.isEmpty())return true;
        note.setText("Нет в инвентаре · "+String.join(", ",missing));return false;
    }
    boolean dirty(){return !skin.equals(state.get("skin").getAsString())||slots(state).stream().anyMatch(slot->!selected(slot).equals(state.has(slot)?state.get(slot).getAsString():""));}
    void save(){if(state==null||busy||!savable())return;
        send(apply(skin,fitting,state),true);
    }
}

