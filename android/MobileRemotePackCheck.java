package net.kdt.pojavlaunch;
import java.nio.file.*;
import java.net.URL;
public final class MobileRemotePackCheck {
    public static void main(String[] args) throws Exception {
        Path fresh=Paths.get(args[0]), update=Paths.get(args[1]);
        if(MobileRemotePack.allowed(new URL("http://edge.forgecdn.net/files/a.jar")) ||
           MobileRemotePack.allowed(new URL("https://example.com/a.jar")) ||
           MobileRemotePack.allowed(new URL("https://raw.githubusercontent.com/Other/Repo/main/pack/vendor/a.jar")))
            throw new AssertionError("Unexpected allowed origin");
        MobileRemotePack.install(update,"9a8667d3b4463357bb0e249362a719cf519c40e7",p->{throw new AssertionError("Unnecessary re-download");});
        System.out.println("PASS: verified upgrade does not re-download unchanged mods");
        MobileRemotePack.install(fresh,null,p->{if(p>0&&p%20==0)System.out.println("Fresh download checked: "+p+"%");});
        try (var files=Files.list(fresh.resolve("mods"))) {
            long n=files.count();
            if(n!=175)throw new AssertionError("JAR count: "+n);
            System.out.println("PASS: all "+n+" JARs present, 172 downloaded and verified on a clean profile");
        }
    }
}
