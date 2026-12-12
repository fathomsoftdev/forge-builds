package com.forge.builds;

/**
 * KNOWN 1.0 CHANGES (temporary). The app's gem data is still PoB2 0.24 (0.5 game data); these are the
 * 1.0 differences DOT confirmed from the 1.0 export text. Shown as a note on the skill only; the numbers
 * PoB calculates are NOT changed. Delete this file and its two call sites (MainActivity.skills and
 * MainActivity.gemDetails, search "KnownChanges") once PoB2 ships 1.0 gem data.
 */
final class KnownChanges {
  private KnownChanges(){}
  static final String TITLE="Known 1.0 changes (app still uses 0.5 gem data)";
  /** Gem name, note. */
  private static final String[][] GEMS={
    {"Gas Arrow","At gem level 20 in 1.0: explosion 281% → 876%, cloud 218% → 779%; applies one Necrotic Poison; no longer auto-detonates on Ignited enemies."},
    {"Barrage","1.0: chance to gain a charge 20% → 10%."},
    {"Projected Mirage","Projected Mirage (Mirage Archer) 1.0: reservation efficiency 40% → 20%."},
    {"Mirage Archer","Projected Mirage (Mirage Archer) 1.0: reservation efficiency 40% → 20%."},
  };
  /** The 1.0 note for a gem, or null. */
  static String note(String gemName){if(gemName==null)return null;for(String[] g:GEMS)if(g[0].equalsIgnoreCase(gemName.trim()))return g[1];return null;}
}
