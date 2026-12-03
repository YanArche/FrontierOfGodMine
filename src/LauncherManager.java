import java.awt.Desktop;
import javax.swing.*;

final class LauncherManager {
    static void open(JFrame owner,JButton settings,Runnable importPack){
        var dialog=new JDialog(owner,"Менеджер WoidWatch",true);
        var panel=Look.dialog(dialog,"Менеджер","Настройки, файлы сборки и сервер сообщества.");
        var status=Look.label(" ",13,Look.GOLD,false);
        var configure=Look.button("Настройки лаунчера",false);
        var folder=Look.button("Открыть папку сборки",false);
        var attach=Look.button("Подключить другую папку сборки…",false);
        var server=Look.button("Настроить адрес сервера",false);
        var staff=Look.button("Управление аккаунтами",false);
        panel.add(staff);staff.addActionListener(e->StaffPanel.open(dialog));
        panel.add(configure);panel.add(folder);panel.add(attach);panel.add(server);panel.add(status);
        configure.addActionListener(e->{dialog.dispose();settings.doClick();});
        folder.addActionListener(e->{try{Desktop.getDesktop().open(Library.location().toFile());}catch(Exception failure){status.setText("Не удалось открыть папку сборки.");}});
        attach.addActionListener(e->{dialog.dispose();importPack.run();});
        server.addActionListener(e->Community.admin(owner,server,status));
        dialog.pack();dialog.setLocationRelativeTo(owner);dialog.setVisible(true);
    }
}
