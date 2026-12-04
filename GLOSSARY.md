# Podcasts

Domain terminology for episode playback, queue management, and player state.

## Language

**Active Episode**:
The single episode currently loaded into the player, mini-player, and widget, regardless of whether audio is playing or paused.
_Avoid_: Currently playing episode (when referring to a paused or idle loaded episode)

**Playing**:
The state in which audio for the active episode is actively outputting or buffering (`PLAYING` or `LOADING`).

**Queue**:
An ordered list of episodes scheduled for sequential playback. An active episode in the queue remains at its position until completed or removed; when auto-play is enabled, completion advances to the next higher-positioned item (or the lowest-positioned item if the active episode is not in the queue).

**Completed**:
An episode marked as finished. It is removed from the queue, excluded from auto-play advancement, and starts from the beginning if replayed.
_Avoid_: Finished (when referring to the episode's stored status)
