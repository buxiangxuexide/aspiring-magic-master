// Example KubeJS 6 (Minecraft 1.20.1) integration for 憧憬成为魔法大师.
// Copy into <game dir>/kubejs/server_scripts/ and adapt to your pack.
// This is a demonstration, not installed by the mod automatically.
// KubeJS APIs can differ between minor versions; adjust as needed for your pack.

// Give one talent point when a player joins the server.
// Run from the server command source so it works for players without OP.
PlayerEvents.loggedIn(event => {
  event.server.runCommandSilent(`irontalents points add ${event.player.username} 1`)
})
