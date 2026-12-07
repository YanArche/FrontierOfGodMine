package net.kdt.pojavlaunch;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public final class MobileGraphicsProbeChecks {
    static void equals(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected "+expected+"; got "+actual);
    }
    public static void main(String[] args) throws Exception {
        Path base=Paths.get(args[0]);
        Path game=Files.createTempDirectory(base,"ww-game-");
        Path dir=Files.createTempDirectory(base,"ww-state-");
        Files.createDirectory(game.resolve("config"));
        Path opt=game.resolve("options.txt");
        Path lights=game.resolve("config/lambdynlights.toml");
        Path fly=game.resolve("config/flywheel-client.toml");
        String oldOpt="renderDistance:5\r\nentityDistanceScaling:0.75\r\nkey_key.jump:key.keyboard.space\r\n";
        String oldLights="# comment\r\nmode = \"fancy\"  # inline\r\nentities=true\r\n";
        Files.write(opt,oldOpt.getBytes(StandardCharsets.UTF_8));
        Files.write(lights,oldLights.getBytes(StandardCharsets.UTF_8));
        Files.write(fly,"lightSmoothness = \"SMOOTH\"\nlightSmoothness = \"SMOOTH\"\n".getBytes(StandardCharsets.UTF_8));
        equals(3,MobileGraphicsProbe.run(game,dir,"light+geometry"));
        equals(oldLights.replace("fancy","off"),new String(Files.readAllBytes(lights),StandardCharsets.UTF_8));
        equals(oldOpt.replace("Distance:5","Distance:4").replace(":0.75",":0.5"),new String(Files.readAllBytes(opt),StandardCharsets.UTF_8));
        equals(0,MobileGraphicsProbe.run(game,dir,"light+geometry"));
        // Unrelated changes and manual overrides of the tested key must survive.
        String edited=oldOpt.replace("Distance:5","Distance:7").replace(":0.75",":0.5").replace("space","j");
        Files.write(opt,edited.getBytes(StandardCharsets.UTF_8));
        equals(2,MobileGraphicsProbe.run(game,dir,"restore"));
        equals(edited.replace(":0.5",":0.75"),new String(Files.readAllBytes(opt),StandardCharsets.UTF_8));
        equals(oldLights,new String(Files.readAllBytes(lights),StandardCharsets.UTF_8));
        equals(0,MobileGraphicsProbe.run(game,dir,"restore"));
        try { MobileGraphicsProbe.run(game,dir,"../../surprise"); throw new AssertionError("arbitrary mode"); }
        catch(IllegalArgumentException expected) {}
        if(args.length>1){
            Path extracted = Paths.get(args[1]);
            String[] files={"options.txt", "config/lambdynlights.toml", "config/flywheel-client.toml", "config/sable-client.toml"};
            java.util.Map<Path,byte[]> saved = new java.util.HashMap<>();
            for(String file : files){
                Path p=extracted.resolve(file); saved.put(p, Files.readAllBytes(p));
            }
            equals(5,MobileGraphicsProbe.run(extracted,dir,"light+geometry"));
            equals(5,MobileGraphicsProbe.run(extracted,dir,"restore"));
            for(java.util.Map.Entry<Path,byte[]> pair:saved.entrySet())
                equals(true, java.util.Arrays.equals(pair.getValue(), Files.readAllBytes(pair.getKey())));
            System.out.println("PASS: actual 10000008 payload, five configured values, byte-for-byte restore");
        }
        System.out.println("PASS: exact keys only, commented TOML and CRLF, duplicate skip, idempotency, selective restore and manual edits retained");
    }
}
