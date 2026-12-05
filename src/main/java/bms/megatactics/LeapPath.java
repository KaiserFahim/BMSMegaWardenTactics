package bms.megatactics;
final class LeapPath {
  record Point(double x,double y,double z) {}
  static Point at(double sx,double sy,double sz,double tx,double ty,double tz,double progress,double height){
    double p=Math.max(0,Math.min(1,progress));
    return new Point(sx+(tx-sx)*p,sy+(ty-sy)*p+4*height*p*(1-p),sz+(tz-sz)*p);
  }
}
