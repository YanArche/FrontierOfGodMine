package ww.economy;
record InputAwareActivity(double x,double y,double z,float yaw,float pitch,long action,long lastInput) {
  private static final long INPUT_GRACE_MILLIS=5000;
  static final long MAX_SIGNAL_AGE=1600, NO_INPUT=Long.MIN_VALUE;
  InputAwareActivity observe(InputAwareActivity current,long now,boolean passenger,long lastMotionKey) {
    double dx=x-current.x, dz=z-current.z, dy=y-current.y;
    boolean signal=lastMotionKey!=NO_INPUT && lastMotionKey<=now && now-lastMotionKey<=MAX_SIGNAL_AGE;
    boolean moved= !passenger && signal && dx*dx+dy*dy+dz*dz>.0025;
    float angleDelta=Math.abs(Math.IEEEremainder(yaw-current.yaw,360.))>0.5?1:0;
    boolean input=signal&&!passenger&&(current.action>action||moved||angleDelta>0||Math.abs(pitch-current.pitch)>.5);
    return new InputAwareActivity(current.x,current.y,current.z,current.yaw,current.pitch,current.action,input?now:NO_INPUT);
  }
  boolean active(long now){return lastInput!=NO_INPUT && now>=lastInput && now-lastInput<INPUT_GRACE_MILLIS;}
}

