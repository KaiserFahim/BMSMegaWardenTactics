package bms.megatactics;
import java.util.*;
final class TacticsState {
  record Swing(long closes,long hitSerial) {}
  final Deque<Swing> swings=new ArrayDeque<>();
  long hitSerial,lastHit,lastAttack,nextAction,lastLeap,lastSwing=-10000; int misses; boolean busy;
  TacticsState(long now){lastHit=now;lastLeap=now;}
  void swing(long now,int window){lastSwing=now;swings.add(new Swing(now+window,hitSerial));}
  void hit(long now){hitSerial++;lastHit=now;misses=0;}
  void expire(long now){while(!swings.isEmpty()&&swings.peek().closes()<=now){Swing s=swings.remove();if(s.hitSerial()==hitSerial)misses++;else misses=0;}}
  boolean ready(long now,int attackers,int threshold,int drought){return ready(now,attackers,threshold,drought,280);}
  boolean ready(long now,int attackers,int threshold,int drought,int maximumGap){return !busy&&now>=nextAction&&lastAttack>0&&now-lastAttack<=240&&attackers>0&&(misses>=threshold||now-lastHit>=drought||now-lastLeap>=maximumGap);}
  void begin(long now,int cooldown){busy=true;lastLeap=now;nextAction=now+cooldown;misses=0;swings.clear();}
}
