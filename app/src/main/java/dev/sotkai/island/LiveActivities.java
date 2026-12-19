package dev.sotkai.island;

final class LiveActivities {
    static final int CLOCK = 0;
    static final int MUSIC = 1;
    static final int TIMER = 2;
    static final int ROUTE = 4;
    static final int DOWNLOAD = 5;

    private boolean timerActive;
    private boolean musicActive;
    private boolean routeActive;
    private boolean downloadActive;

    private int currentItem = CLOCK;
    private boolean userSelected;

    int update(boolean timer, boolean music, boolean route, boolean download) {
        boolean routeNewlyActivated = route && !routeActive;
        timerActive = timer;
        musicActive = music;
        routeActive = route;
        downloadActive = download;

        if (routeNewlyActivated) {
            currentItem = ROUTE;
            userSelected = false;
        } else if (!userSelected || !isActive(currentItem) || count() == 1) {
            currentItem = selectByPriority();
            userSelected = false;
        }
        return currentItem;
    }

    int cycle(int direction) {
        userSelected = count() > 1;
        int start = currentItem;
        int next = currentItem;
        int steps = 0;
        do {
            next = direction > 0 ? nextInOrder(next) : prevInOrder(next);
            if (isActive(next)) {
                currentItem = next;
                return currentItem;
            }
        } while (next != start && ++steps < 6);
        return currentItem;
    }

    int current() {
        return currentItem;
    }

    int count() {
        int c = 1;
        if (timerActive) c++;
        if (musicActive) c++;
        if (routeActive) c++;
        if (downloadActive) c++;
        return c;
    }

    void reset() {
        timerActive = false;
        musicActive = false;
        routeActive = false;
        downloadActive = false;
        currentItem = CLOCK;
        userSelected = false;
    }

    private boolean isActive(int item) {
        switch (item) {
            case TIMER: return timerActive;
            case MUSIC: return musicActive;
            case ROUTE: return routeActive;
            case DOWNLOAD: return downloadActive;
            case CLOCK: return true;
            default: return false;
        }
    }

    private int selectByPriority() {
        if (routeActive) return ROUTE;
        if (timerActive) return TIMER;
        if (musicActive) return MUSIC;
        if (downloadActive) return DOWNLOAD;
        return CLOCK;
    }

    private int nextInOrder(int item) {
        switch (item) {
            case ROUTE: return TIMER;
            case TIMER: return MUSIC;
            case MUSIC: return DOWNLOAD;
            case DOWNLOAD: return CLOCK;
            default: return ROUTE;
        }
    }

    private int prevInOrder(int item) {
        switch (item) {
            case ROUTE: return CLOCK;
            case TIMER: return ROUTE;
            case MUSIC: return TIMER;
            case DOWNLOAD: return MUSIC;
            default: return DOWNLOAD;
        }
    }
}
