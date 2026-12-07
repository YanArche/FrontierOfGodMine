package net.kdt.pojavlaunch;

/** Conservative Java heap guidance; Android, graphics and native allocations are separate. */
public final class WoidWatchMemoryBudget {
    public static final int STEP_MIB=128, MIN_MIB=1024, DEFAULT_MAX_MIB=2560;
    private static final int MANUAL_MAX_MIB=6144;
    private static final long MIB=1024L*1024L;
    private WoidWatchMemoryBudget(){}

    private static int positiveStep(long value){
        return (int)(Math.min(MANUAL_MAX_MIB,Math.max(0,value))/STEP_MIB)*STEP_MIB;
    }
    public static long toMiB(long bytes){return Math.max(0,bytes)/MIB;}
    public static int physicalCeiling(long totalBytes){
        // Only Linux-visible physical RAM; storage-backed RAM expansion does not count.
        long physical=toMiB(totalBytes);
        // Use the physical RAM Android actually sees, not the advertised size.
        int tier=physical>=14*1024?6144:physical>=10*1024?4096:2560;
        long percentage=physical>=10*1024?40:36;
        return positiveStep(Math.min(tier,physical*percentage/100));
    }
    public static int currentCeiling(long totalBytes,long availableBytes,long lowThresholdBytes,boolean lowMemory){
        if(lowMemory||availableBytes<=0)return 0;
        // A measured 2560 MiB Java heap produced 4.2–4.6 GiB total process PSS.
        // Leave at least 2.25 GiB for native/graphics and 512 MiB above Android's low threshold.
        long reserve=2304+Math.max(512,toMiB(lowThresholdBytes));
        long available=Math.min(toMiB(totalBytes),toMiB(availableBytes));
        return Math.min(physicalCeiling(totalBytes),positiveStep(available-reserve));
    }
    public static int freshDefault(long totalBytes,int engineDefault){
        int safe=physicalCeiling(totalBytes);
        // Keep a fresh install at the engine's own starting level or lower; never raise a saved value.
        int start=Math.min(Math.max(0,engineDefault),DEFAULT_MAX_MIB);
        return safe>0?Math.min(start,safe):Math.min(start,2048);
    }
    public static boolean canSave(int mib,int ceiling){
        return mib>=MIN_MIB&&mib<=ceiling&&mib%STEP_MIB==0;
    }
}
