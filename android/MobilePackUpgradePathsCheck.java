package net.kdt.pojavlaunch;
import java.nio.file.*;
import com.google.gson.JsonObject;

public final class MobilePackUpgradePathsCheck {
    public static void main(String[] args) throws Exception {
        Path root=Paths.get(args[0]);
        for(String name : new String[]{"06", "08", "10", "11"}){
            Path row=root.resolve(name), game=row.resolve("profile"), stage=row.resolve("payload");
            JsonObject plan=MobilePackUpdate.json(stage.resolve(MobilePackUpdate.MANIFEST));
            String prior=MobilePackUpdate.revision(MobilePackUpdate.json(game.resolve(MobilePackUpdate.MANIFEST)));
            JsonObject expected=plan.getAsJsonObject("upgradePlans").getAsJsonObject(prior);
            MobilePackUpdate.update(game,stage);
            if(!MobilePackUpdate.revision(plan).equals(MobilePackUpdate.revision(MobilePackUpdate.json(game.resolve(MobilePackUpdate.MANIFEST)))))throw new AssertionError("Wrong revision");
            for (var entry:expected.entrySet()) {
                String want=entry.getValue().getAsJsonObject().get("new").getAsString();
                if(!want.equals(MobilePackUpdate.hash(game.resolve(entry.getKey()))))
                    throw new AssertionError(entry.getKey());
            }
            if(!Files.readString(game.resolve("options.txt")).equals("guiScale:5\n")
                ||!Files.readString(game.resolve("saves/Fixture/level.dat")).equals("private-world")
                ||!Files.readString(game.resolve("mods/custom.jar")).equals("personal-mod"))
                throw new AssertionError("Personal data overwritten");
            System.out.println("PASS: known "+name+" -> current, "+expected.size()+" exact files and personal data preserved");
        }
        for(String name : new String[]{"unknown","modified"}){
            Path row=root.resolve(name), game=row.resolve("profile"), stage=row.resolve("payload");
            String before=MobilePackUpdate.hash(game.resolve(MobilePackUpdate.MANIFEST));
            try {MobilePackUpdate.update(game,stage);throw new AssertionError("Should reject "+name);}
            catch(java.io.IOException expected){}
            if(!before.equals(MobilePackUpdate.hash(game.resolve(MobilePackUpdate.MANIFEST))))
                throw new AssertionError("Reject changed manifest");
            System.out.println("PASS: rejected "+name+" without marking the profile updated");
        }
    }
}
