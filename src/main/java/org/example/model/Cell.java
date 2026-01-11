package org.example.model;

/**
 * Represents a single cell (column value) in a row.
 * Contains value, timestamp, and tombstone marker.
 */
public class Cell {
    private final String columnName;
    private final String value;
    private final long timestamp;
    private final boolean isTombstone;

    public Cell(String columnName, String value, long timestamp) {
        this.columnName = columnName;
        this.value = value;
        this.timestamp = timestamp;
        this.isTombstone = false;
    }

    /**
     * Private constructor for tombstone creation
     */
    private Cell(String columnName, String value, long timestamp, boolean isTombstone) {
        this.columnName = columnName;
        this.value = value;
        this.timestamp = timestamp;
        this.isTombstone = isTombstone;
    }

    /**
     * Creates a tombstone cell (deletion marker)
     */
    public static Cell tombstone(String columnName, long timestamp) {
        return new Cell(columnName, null, timestamp, true);
    }

    public String getColumnName() {
        return columnName;
    }

    public String getValue() {
        return value;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public boolean isTombstone() {
        return isTombstone;
    }

    @Override
    public String toString() {
        if (isTombstone) {
            return String.format("Cell{column='%s', value=TOMBSTONE, timestamp=%d}", columnName, timestamp);
        }
        return String.format("Cell{column='%s', value='%s', timestamp=%d}", columnName, value, timestamp);
    }
}

