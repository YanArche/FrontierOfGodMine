package ww.economy;

record ActivitySample(double x,double z,float yaw,float pitch,long action,long lastInput) {
    private static final long INPUT_GRACE_MILLIS=5000;

    ActivitySample observe(ActivitySample current,long now,boolean passenger){
        double dx=x-current.x,dz=z-current.z;
        boolean moved=!passenger&&dx*dx+dz*dz>.0025;
        boolean input=current.action>action||moved||Math.abs(yaw-current.yaw)>.5||Math.abs(pitch-current.pitch)>.5;
        return new ActivitySample(current.x,current.z,current.yaw,current.pitch,current.action,input?now:lastInput);
    }

    boolean active(long now){
        return lastInput!=Long.MIN_VALUE&&now-lastInput<INPUT_GRACE_MILLIS;
    }
}
