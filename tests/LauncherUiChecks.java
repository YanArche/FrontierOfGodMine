import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

class LauncherUiChecks {
    private static volatile Throwable failure;
    private static <T extends Component> T find(Container root,Class<T> type,java.util.function.Predicate<T> check){
        for(Component child:root.getComponents()){
            if(type.isInstance(child)&&check.test(type.cast(child)))return type.cast(child);
            if(child instanceof Container group){
                var match=find(group,type,check);if(match!=null)return match;
            }
        }
        return null;
    }
    private static void save(JDialog dialog,Path file)throws Exception{
        var pane=dialog.getContentPane();
        var image=new BufferedImage(pane.getWidth(),pane.getHeight(),BufferedImage.TYPE_INT_RGB);
        var graphics=image.createGraphics();
        try{pane.printAll(graphics);}finally{graphics.dispose();}
        ImageIO.write(image,"png",file.toFile());
    }
    private static void checkWindow(Path root,String mode,String expected)throws Exception{
        Files.writeString(root.resolve("mode"),mode);
        SwingUtilities.invokeAndWait(()->{
            long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(18);
            var timer=new Timer(150,null);
            var shopOpened=new boolean[1];
            timer.addActionListener(event->{
                for(Window window:Window.getWindows())if(window instanceof Wardrobe wardrobe&&wardrobe.isShowing()){
                    var badge=wardrobe.balance;
                    if(!badge.getText().equals(expected)&&System.nanoTime()<deadline)return;
                    if(mode.equals("positive")&&!shopOpened[0]&&badge.getText().equals(expected)){
                        shopOpened[0]=true;
                        find(wardrobe,JButton.class,b->b.getText().equals("Магазин")).doClick();
                        return;
                    }
                    timer.stop();
                    try{
                        if(!badge.isShowing()||badge.getWidth()<badge.getPreferredSize().width
                            ||!badge.getText().equals(expected)||!badge.isOpaque()
                            ||find(wardrobe,JButton.class,b->b.getText().equals("Промокод"))==null)
                            throw new AssertionError(mode+" "+badge.getText());
                        save(wardrobe,root.resolve(mode+".png"));
                    }catch(Throwable e){failure=e;}
                    finally{wardrobe.dispose();}
                    return;
                }
            });
            timer.start();new Wardrobe(null,()->{});
        });
        if(failure!=null)throw new AssertionError(failure);
    }
    private static void checkStaff(Path root,boolean modern)throws Exception{
        Files.writeString(root.resolve("mode"),modern?"modern":"legacy");
        SwingUtilities.invokeAndWait(()->{
            long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(18);
            var timer=new Timer(150,null);
            timer.addActionListener(event->{
                for(Window window:Window.getWindows())if(window instanceof JDialog dialog&&dialog.isShowing()
                    &&dialog.getTitle().equals("Управление аккаунтами WoidWatch")){
                    var table=find(dialog,JTable.class,t->true);
                    if(table.getRowCount()==0&&System.nanoTime()<deadline)return;
                    timer.stop();
                    try{
                        if(table.getColumnCount()!=6||table.getRowCount()!=2)throw new AssertionError("Missing staff UI");
                        boolean owner=false;
                        for(int row=0;row<table.getRowCount();row++){
                            if(!modern&&!table.getValueAt(row,2).equals("—"))throw new AssertionError("Invented balance");
                            if(modern&&(!table.getValueAt(row,2).equals(19L)||!table.getValueAt(row,3).equals("2 ч 02 мин")
                                ||!table.getValueAt(row,4).equals("3 ч 00 мин")||!table.getValueAt(row,5).equals(4)))
                                throw new AssertionError("Missing server statistics");
                            if(table.getValueAt(row,1).equals("Владелец"))owner=true;
                        }
                        if(!owner||!modern&&find(dialog,JLabel.class,l->l.getText().contains("Сервер пока не отдаёт статистику"))==null)
                            throw new AssertionError("Missing role or compatibility message");
                        save(dialog,root.resolve(modern?"current-staff.png":"legacy-staff.png"));
                    }catch(Throwable e){failure=e;}
                    finally{dialog.dispose();}
                    return;
                }
            });
            timer.start();StaffPanel.open(null);
        });
        if(failure!=null)throw new AssertionError(failure);
    }
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[0]);
        Pack.write(AccountPanel.MODE,"test");
        SwingUtilities.invokeAndWait(Look::defaults);
        Pack.write(AccountPanel.cache(true),WoidAccount.protect(Files.readString(root.resolve("player")),true,AccountPanel.slot(true)));
        checkWindow(root,"positive","Монеты: 19");
        checkWindow(root,"zero","Монеты: 0");
        checkWindow(root,"error","Баланс недоступен");
        Pack.write(AccountPanel.cache(true),WoidAccount.protect(Files.readString(root.resolve("owner")),true,AccountPanel.slot(true)));
        checkStaff(root,false);
        checkStaff(root,true);
        System.out.println("PASS: wardrobe badge positive, zero and error; legacy and modern statistics and owner visibility");
    }
}
