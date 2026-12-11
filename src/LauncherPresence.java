import com.google.gson.JsonObject;
import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** Account-scoped proof that a desktop launcher is running, not game presence. */
final class LauncherPresence {
    static final int INTERVAL_MS=30_000;
    private LauncherPresence(){}

    static void start(JFrame frame){
        var pulse=new Timer(INTERVAL_MS,ignored->heartbeat());
        pulse.setInitialDelay(0);
        frame.addWindowListener(new WindowAdapter(){
            @Override public void windowClosed(WindowEvent e){pulse.stop();}
        });
        pulse.start();
    }

    private static void heartbeat(){
        new SwingWorker<Void,Void>(){
            protected Void doInBackground(){
                try{
                    boolean test=AccountPanel.test();
                    String token=AccountPanel.token(test);
                    if(token==null)return null;
                    var body=new JsonObject();body.addProperty("op","launcher_heartbeat");
                    AccountPanel.api(test,"/desktop/social",body,token);
                }catch(Exception unavailable){
                    // Old servers and network outages expose no presence; never fake a result.
                }
                return null;
            }
        }.execute();
    }
}
