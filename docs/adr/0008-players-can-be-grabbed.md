---
status: proposed
---
# Players can be Grabbed and carried on the Actuators

Until now a Grab never takes a player: a held mob is Pinned (no attacks, no AI) so the Grab is safe for the wearer, and players
have no such state. Some servers want to carry a friend, a captive or a mob-free build partner. We propose letting the Grab take any
player, with the held player free to attack and use items while held.

A held player rides an invisible, zero-size armor stand (tag `tentaworks_carrier`) that the server moves each tick. A player's own
position is driven by their client, so a plain position would be overwritten each tick; a ride is kept by the game.

## Consequences

- Holding a player is not Pinned: the held player can attack and use items, and can hit the wearer.
- A held player cannot start a Grab, and a player who holds someone cannot be grabbed, so a chain of holds cannot form.
- Sneak cannot dismount a held player; every other end of a hold (set down, throw, logout, death, dimension, timeout) detaches them.
- Server config: `grab.players` (default on) turns the feature off, `grab.playerMaxSeconds` (default 0, no limit) ends a hold after
  that many seconds.
- A held player sees an action-bar line naming the holder.
- Stale carrier stands left by a crash are removed at start and every 100 ticks.

Not decided here: whether the held player should be able to leave on their own (Double Jump), and what happens to a player set
down over lava or a void. Both are open.
