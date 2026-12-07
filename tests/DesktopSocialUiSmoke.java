import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import javax.imageio.ImageIO;

final class DesktopSocialUiSmoke {
    static <T> T edt(Callable<T> code)throws Exception{
        var task=new FutureTask<T>(code);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
    static <T extends Component> T find(Component root, Class<T> cls, Predicate<T> has){
        if(cls.isInstance(root) && has.test(cls.cast(root)))return cls.cast(root);
        if(root instanceof Container c)for(var child:c.getComponents()){
            T item=find(child,cls,has);if(item!=null)return item;
        }
        return null;
    }
    static void waitFor(Callable<Boolean> ok,String reason)throws Exception{
        long stop=System.nanoTime()+TimeUnit.SECONDS.toNanos(19);
        while(System.nanoTime()<stop){
            if(edt(ok))return;
            Thread.sleep(100);
        }
        throw new AssertionError(reason);
    }
    static void layout(Container node){
        node.doLayout();
        for(var child:node.getComponents())if(child instanceof Container c)layout(c);
    }
    static void screenshot(Container target,Path path)throws Exception{
        edt(()->{
            target.setSize(730,540);
            layout(target);
            var shot=new BufferedImage(730,540,BufferedImage.TYPE_INT_RGB);
            var graphics=shot.createGraphics();
            target.printAll(graphics);
            graphics.dispose();
            if(!ImageIO.write(shot,"PNG",path.toFile()))throw new AssertionError("PNG unavailable");
            return null;
        });
    }
    static void click(Component view,String label)throws Exception{
        edt(()->{
            var b=find(view,JButton.class,i->i.getText().equals(label));
            if(b==null || !b.isEnabled())throw new AssertionError("Missing or unavailable button: "+label);
            b.doClick();
            return null;
        });
    }
    public static void main(String[] args)throws Exception{
        FriendsPanel frame=null;
        try{
            var output=Path.of(args[0]);
            if(!LauncherUpdates.home().startsWith(output.resolve("profile")))throw new AssertionError("Not a fixture profile");
            Files.createDirectories(LauncherUpdates.home());
            Files.writeString(AccountPanel.MODE,"test");
            if(!AccountPanel.test())throw new AssertionError("Not loopback mode");
            Files.writeString(AccountPanel.cache(true),WoidAccount.protect(System.getenv("VW_SYNTHETIC_TOKEN"),true,AccountPanel.slot(true)));
            frame=edt(()->{Look.defaults();return new FriendsPanel();});
            var dialog=frame;
            var view=frame;
            boolean checkChat=args.length>1&&args[1].equals("chat");
            String chatButton=checkChat?"Чат · 1":"Чат";
            waitFor(()->find(view,JButton.class,b->b.getText().equals(chatButton))!=null,"fixture friendship not found");
            if(edt(()->find(view,JLabel.class,b->b.getText().equals("Лаунчер открыт")))==null)
                throw new AssertionError("Authenticated launcher heartbeat missing from UI");
            screenshot(view,output.resolve("qa-friends-presence.png"));
            click(view,"Профиль");
            waitFor(()->find(view,FriendsPanel.FriendHead.class,h->h.skin!=null)!=null,"real fixture skin API not shown");
            screenshot(view,output.resolve(checkChat?"qa-friend-profile-chat-build.png":"qa-friend-profile.png"));
            click(view,"Открыть чат");
            waitFor(()->find(view,JTextArea.class,a->a.getText().contains("Добро пожаловать на Фронтир."))!=null,
                    "friend message did not load");
            if(checkChat && edt(()->find(view,JLabel.class,i->i.getText().equals("Переписки")))==null)
                throw new AssertionError("dialog navigation not shown");
            edt(()->{
                var input=find(view,JTextField.class,Component::isVisible);
                if(input==null)throw new AssertionError("No visible composer");
                input.setText("Сообщение из тестового клиента.");
                return null;
            });
            click(view,"Отправить");
            waitFor(()->find(view,JTextArea.class,a->a.getText().contains("Сообщение из тестового клиента."))!=null,"reply did not appear");
            screenshot(view,output.resolve(checkChat?"qa-chat.png":"qa-previous-chat.png"));
            System.out.println("PASS: actual Swing Friends, Profile with skin, Chat, and real loopback reply");
        }finally{
            final FriendsPanel opened=frame;
            if(opened!=null)edt(()->{opened.removeAll();return null;});
        }
        System.exit(0);
    }
}
