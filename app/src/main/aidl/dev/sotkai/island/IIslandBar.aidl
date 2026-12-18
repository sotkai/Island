package dev.sotkai.island;

// Deliberately narrow. No commands, masks, package names or user IDs are accepted.
interface IIslandBar {
    boolean hide(IBinder owner) = 1;
    boolean restore() = 2;
    // Reserved shutdown transaction used by Shizuku UserService.
    void destroy() = 16777114;
}
