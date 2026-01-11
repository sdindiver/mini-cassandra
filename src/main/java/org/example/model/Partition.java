package org.example.model;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents a partition - the main unit of data distribution in Cassandra.
 * A partition contains multiple rows keyed by row key (simplified clustering column).
 * 
 * Note: In real Cassandra, rows are ordered by clustering columns.
 * Our simplified implementation uses HashMap, so rows are NOT ordered.
 * 
 * For proper clustering column support (ordering, range queries), we would need:
 * - SortedMap (TreeMap) instead of HashMap for ordering
 * - Support for multiple clustering columns
 * - Range query methods (getRowsBetween, etc.)
 */
public class Partition {
    private final String partitionKey;
    // Map from row key to Row
    // TODO: In real Cassandra, this would be SortedMap<ClusteringKey, Row> for ordering
    private final Map<String, Row> rows;

    public Partition(String partitionKey) {
        this.partitionKey = partitionKey;
        this.rows = new HashMap<>();
    }

    /**
     * Writes a cell to this partition at the specified row key.
     */
    public void write(String rowKey, Cell cell) {
        Row row = rows.computeIfAbsent(rowKey, k -> new Row(k));
        row.addCell(cell);
    }

    /**
     * Reads a row from this partition.
     * Returns null if row doesn't exist.
     */
    public Row readRow(String rowKey) {
        return rows.get(rowKey);
    }

    /**
     * Deletes a column in a row by creating a tombstone.
     */
    public void delete(String rowKey, String columnName, long timestamp) {
        Row row = rows.computeIfAbsent(rowKey, k -> new Row(k));
        row.addCell(Cell.tombstone(columnName, timestamp));
    }

    /**
     * Merges another partition into this partition.
     * Used during read path to merge data from memtable and SSTables.
     */
    public void merge(Partition other) {
        for (Map.Entry<String, Row> entry : other.rows.entrySet()) {
            Row existingRow = rows.get(entry.getKey());
            if (existingRow == null) {
                rows.put(entry.getKey(), entry.getValue());
            } else {
                existingRow.merge(entry.getValue());
            }
        }
    }

    public String getPartitionKey() {
        return partitionKey;
    }

    public Map<String, Row> getRows() {
        return rows;
    }

    @Override
    public String toString() {
        return String.format("Partition{key='%s', rows=%d}", partitionKey, rows.size());
    }
}

