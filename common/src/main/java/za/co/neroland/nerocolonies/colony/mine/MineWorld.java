package za.co.neroland.nerocolonies.colony.mine;

import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Fitting;

/** What {@link MineRules} sees of the world and may do to it (since 2.0.0). Tests play it on a grid. */
public interface MineWorld {

    /** What is in a cell, as far as digging goes. */
    enum Kind {
        /** Air, or a plant that gives way. */
        OPEN,
        SOLID,
        /** Sand, gravel and the like: solid, until there is a hole below it. */
        FALLING,
        ORE,
        /** The ore the colony looks for. */
        WANTED,
        FLUID,
        /** The shell of a crystal pocket. It is left alone. */
        CRYSTAL,
        /** Anything the mine must not touch: bedrock, protected blocks, buildings. */
        FIXED,
        /** Not loaded, or somebody stands in it. Nothing is done until that changes. */
        UNKNOWN
    }

    /** How building a part went. */
    enum Fit {
        BUILT, NO_SUPPORT, NO_LIGHT
    }

    Kind kind(Cell cell);

    /** Whether this open or flooded cell must be left alone: something built touches it, or it can't be closed. */
    boolean livedIn(Cell cell);

    /** Whether the cell and everything around it lies in the colony's own ground. */
    boolean allowed(Cell cell);

    /** Plain blocks in storage to close holes with, counted up to {@code most}. */
    int fill(int most);

    /** Puts a plain block from storage into the cell. */
    void close(Cell cell);

    /** Breaks the block and puts what it gives into storage. */
    void open(Cell cell);

    Fit fit(Fitting fitting);

    /** Uses up one good tool from storage, for the next stretch of a deep shaft. */
    boolean payTool();

    /** A cave or a crystal pocket was met at this cell, seen from {@code direction}, and closed off. */
    void found(Mine.Found found, Cell cell, int direction);
}
