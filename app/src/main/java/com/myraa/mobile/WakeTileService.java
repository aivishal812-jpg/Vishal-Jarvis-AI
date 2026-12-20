package com.myraa.mobile;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: one tap pauses/resumes the "Hey Jarvis" wake mic,
 *  so the microphone indicator is always under the user's control. */
public final class WakeTileService extends TileService {
  @Override public void onStartListening() { refresh(); }
  private void refresh() {
    Tile tile = getQsTile(); if (tile == null) return;
    boolean on = JarvisPrefs.wakeWord(this) && !WakeWordService.manuallyPaused;
    tile.setLabel(on ? "VJ listening" : "VJ wake paused");
    tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
    tile.updateTile();
  }
  @Override public void onClick() {
    boolean on = JarvisPrefs.wakeWord(this) && !WakeWordService.manuallyPaused;
    try {
      if (on) {
        startService(new Intent(this, WakeWordService.class).setAction(WakeWordService.PAUSE));
      } else {
        JarvisPrefs.get(this).edit().putBoolean(JarvisPrefs.WAKE_WORD, true).apply();
        WakeWordService.manuallyPaused = false;
        WakeWordService.start(this);
      }
    } catch (RuntimeException ignored) { }
    refresh();
  }
}
