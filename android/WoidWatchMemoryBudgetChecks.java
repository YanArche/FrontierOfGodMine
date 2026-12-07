import net.kdt.pojavlaunch.WoidWatchMemoryBudget;

public final class WoidWatchMemoryBudgetChecks {
    private static long mib(long v){return v*1024L*1024;}
    private static void must(boolean condition,String failure){if(!condition)throw new AssertionError(failure);}
    public static void main(String[] args){
        long redmi=mib(7640), threshold=mib(256);
        must(WoidWatchMemoryBudget.physicalCeiling(redmi)==2560,"measured-device hard cap");
        must(WoidWatchMemoryBudget.currentCeiling(redmi,mib(5500),threshold,false)==2560,"ample real RAM");
        must(WoidWatchMemoryBudget.currentCeiling(redmi,mib(4400),threshold,false)==1536,"less available RAM shrinks ceiling");
        must(WoidWatchMemoryBudget.currentCeiling(redmi,mib(4400),mib(768),false)==1280,"leave Android low-memory margin");
        must(WoidWatchMemoryBudget.currentCeiling(redmi,mib(3400),threshold,false)<1024,"no safe slider when constrained");
        must(WoidWatchMemoryBudget.currentCeiling(redmi,mib(6000),threshold,true)==0,"Android low memory disables options");
        must(WoidWatchMemoryBudget.physicalCeiling(mib(4000))==1408,"lower physical RAM cap despite storage expansion");
        must(!WoidWatchMemoryBudget.canSave(3584,2560)&&WoidWatchMemoryBudget.canSave(2560,2560),"no 3584 on this Redmi");
        long ram12=mib(11520),ram16=mib(15488);
        must(WoidWatchMemoryBudget.currentCeiling(ram12,mib(8500),threshold,false)==4096,"12 GiB manual tier");
        must(WoidWatchMemoryBudget.currentCeiling(ram16,mib(10000),threshold,false)==6144,"16 GiB manual tier");
        must(WoidWatchMemoryBudget.currentCeiling(ram16,mib(5500),threshold,false)==2560,"live pressure still limits high-end devices");
        must(WoidWatchMemoryBudget.freshDefault(ram12,4096)==2560
            &&WoidWatchMemoryBudget.freshDefault(ram16,6144)==2560,"higher manual cap never becomes a default");
        must(!WoidWatchMemoryBudget.canSave(2000,2560)&&!WoidWatchMemoryBudget.canSave(896,2560),"only slider steps");
        must(WoidWatchMemoryBudget.freshDefault(redmi,2048)==2048&&WoidWatchMemoryBudget.freshDefault(mib(4000),2048)==1408,
            "fresh defaults never increase pre-existing engine guidance");
        System.out.println("PASS: physical and available RAM caps, Android reserve, fresh default, save boundaries");
    }
}
