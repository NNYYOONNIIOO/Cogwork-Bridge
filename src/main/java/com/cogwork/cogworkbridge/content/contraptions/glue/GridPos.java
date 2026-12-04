package com.cogwork.cogworkbridge.content.contraptions.glue;

/** Minimal integer block position used by the glue selection core. */
public final class GridPos {
    private final int x;
    private final int y;
    private final int z;

    public GridPos(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public int x() { return x; }
    public int y() { return y; }
    public int z() { return z; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof GridPos)) return false;
        GridPos other = (GridPos) obj;
        return x == other.x
                && y == other.y
                && z == other.z;
    }

    @Override
    public int hashCode() {
        int result = x;
        result = 31 * result + y;
        return 31 * result + z;
    }

    @Override
    public String toString() {
        return "GridPos[x=" + x + ", y=" + y + ", z=" + z + "]";
    }

    public GridPos offset(Direction direction) {
        return new GridPos(x + direction.dx(), y + direction.dy(), z + direction.dz());
    }
}
