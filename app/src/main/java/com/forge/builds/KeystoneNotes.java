package com.forge.builds;
import java.util.ArrayList;
import java.util.Collection;

/**
 * Honesty lines for 1.0 keystones whose effect the bundled PoB2 does not model (DOT's research on the 1.0
 * export text). Display only: nothing here feeds Life, Mana, EHP or DPS.
 */
final class KeystoneNotes {
  private KeystoneNotes(){}
  static final int EMBRACE_THE_NIGHT=14793,TRARTHAN_INGENUITY=33420,EMERGENCY_AID=33255;
  /** Base Maximum Nightguard is 100, +10 to Maximum Nightguard per Level (1.0 keystone text). */
  static int maxNightguard(int level){return 100+10*Math.max(1,Math.min(100,level));}
  /** Lines for the keystones in {@code allocated}; {@code level} is the character level. */
  static ArrayList<String[]> lines(Collection<Integer> allocated,int level){
    ArrayList<String[]> out=new ArrayList<>();
    if(allocated.contains(EMBRACE_THE_NIGHT))out.add(new String[]{"Max Nightguard (Embrace the Night)",maxNightguard(level)+" · untested","Not counted in EHP; the reservation effect is not modelled."});
    if(allocated.contains(TRARTHAN_INGENUITY))out.add(new String[]{"Grenade cost (Trarthan Ingenuity)","Grenades cost 10 Mana Flask charges","Kept separate from Mana; flask sustain is not modelled."});
    if(allocated.contains(EMERGENCY_AID))out.add(new String[]{"Emergency Aid","Companion uses your Life Flask at Low Life","Untested, no effect on numbers."});
    return out;
  }
  /** The line for one keystone node (shown in its details), or null. */
  static String forNode(int hash,int level){
    switch(hash){
      case EMBRACE_THE_NIGHT:return "Max Nightguard at level "+level+": "+maxNightguard(level)+" (untested). Not counted in EHP; the reservation effect is not modelled.";
      case TRARTHAN_INGENUITY:return "Grenades cost 10 Mana Flask charges (kept separate from Mana). Sustain is not modelled.";
      case EMERGENCY_AID:return "Companion uses your Life Flask at Low Life (untested, no effect on numbers).";
      default:return null;
    }
  }
}
