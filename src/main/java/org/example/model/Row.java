package org.example.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents a row in a partition.
 * Contains multiple cells keyed by column name.
 * Latest timestamp wins for conflict resolution.
 */
public class Row {
    private final String rowKey;
    // Map from column name to cell
    private final Map<String, Cell> cells;

    public Row(String rowKey) {
        this.rowKey = rowKey;
        this.cells = new HashMap<>();
    }

    /**
     * Adds or updates a cell in this row.
     * If a cell with the same column name exists, keeps the one with the latest timestamp.
     */
    public void addCell(Cell cell) {
        Cell existingCell = cells.get(cell.getColumnName());
        if (existingCell == null || cell.getTimestamp() > existingCell.getTimestamp()) {
            cells.put(cell.getColumnName(), cell);
        }
    }

    /**
     * Gets a cell by column name.
     * Returns null if column doesn't exist or is deleted (tombstone).
     */
    public Cell getCell(String columnName) {
        Cell cell = cells.get(columnName);
        if (cell != null && cell.isTombstone()) {
            return null; // Deleted column
        }
        return cell;
    }

    public String getRowKey() {
        return rowKey;
    }

    public Map<String, Cell> getCells() {
        Map<String, Cell> result = new HashMap<>();
        for (Map.Entry<String, Cell> entry : cells.entrySet()) {
            if (!entry.getValue().isTombstone()) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    /**
     * Gets all cells including tombstones (used for compaction).
     * Returns a copy of all cells (including deleted ones).
     */
    public Map<String, Cell> getAllCellsIncludingTombstones() {
        return new HashMap<>(cells);
    }

    /**
     * Merges another row into this row.
     * Keeps cells with latest timestamps.
     */
    public void merge(Row other) {
        for (Cell cell : other.cells.values()) {
            addCell(cell);
        }
    }

    /**
     * Removes a cell by column name (used for tombstone purging).
     */
    public void removeCell(String columnName) {
        cells.remove(columnName);
    }

    /**
     * Removes old tombstones (cells that are tombstones and older than threshold).
     * Returns number of tombstones removed.
     */
    public int purgeOldTombstones(long tombstoneThreshold) {
        int purgedCount = 0;
        List<String> toRemove = new ArrayList<>();
        
        for (Map.Entry<String, Cell> entry : cells.entrySet()) {
            Cell cell = entry.getValue();
            if (cell.isTombstone() && cell.getTimestamp() < tombstoneThreshold) {
                toRemove.add(entry.getKey());
                purgedCount++;
            }
        }
        
        for (String columnName : toRemove) {
            cells.remove(columnName);
        }
        
        return purgedCount;
    }

    @Override
    public String toString() {
        return String.format("Row{key='%s', cells=%s}", rowKey, cells);
    }
}

