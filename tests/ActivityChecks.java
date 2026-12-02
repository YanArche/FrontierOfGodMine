package ww.economy;

public class ActivityChecks {
    public static void main(String[] args) {
        var idle=new ActivitySample(0,0,0,0,1000,Long.MIN_VALUE);
        if(idle.active(2000)||idle.observe(idle,6000,false).active(6000))
            throw new AssertionError("Idle login must not earn active time");
        var position=new ActivitySample(1,0,0,0,1000,Long.MIN_VALUE);
        if(idle.observe(position,2000,true).active(2000))
            throw new AssertionError("Passive passenger movement must not count");
        var walked=idle.observe(position,2000,false);
        if(!walked.active(2000)||walked.active(7000))
            throw new AssertionError("Movement must count only within the inactivity window");
        var interaction=new ActivitySample(0,0,0,0,3000,Long.MIN_VALUE);
        if(!idle.observe(interaction,3000,false).active(3000))
            throw new AssertionError("Server-observed interaction must count");
        System.out.println("PASS: active movement, interaction, idle join, passive passenger, AFK expiry");
    }
}
