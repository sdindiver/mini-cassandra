package org.example.storage;

import org.example.model.Cell;
import org.example.model.Partition;

import java.util.HashMap;
import java.util.Map;

/**
 * Memtable - in-memory write buffer.
 * All writes go to memtable first.
 * Eventually flushed to SSTable when full or on demand.
 */
public class Memtable {
    // Map from partition key to Partition
    private final Map<String, Partition> partitions;
    private long sizeBytes; // Approximate size in bytes

    public Memtable() {
        this.partitions = new HashMap<>();
        this.sizeBytes = 0;
    }

    /**
     * Writes a cell to the memtable.
     */
    public void write(String partitionKey, String rowKey, Cell cell) {
        Partition partition = partitions.computeIfAbsent(partitionKey, k -> new Partition(k));
        partition.write(rowKey, cell);
        sizeBytes += estimateCellSize(cell);
    }

    /**
     * Reads a partition from the memtable.
     * Returns null if partition doesn't exist.
     */
    public Partition readPartition(String partitionKey) {
        return partitions.get(partitionKey);
    }

    /**
     * Deletes a column in a row by creating a tombstone.
     */
    public void delete(String partitionKey, String rowKey, String columnName, long timestamp) {
        Partition partition = partitions.computeIfAbsent(partitionKey, k -> new Partition(k));
        partition.delete(rowKey, columnName, timestamp);
        sizeBytes += estimateTombstoneSize(columnName);
    }

    /**
     * Returns all partitions in this memtable.
     * Used during flush to move data to SSTable.
     */
    public Map<String, Partition> getAllPartitions() {
        return new HashMap<>(partitions);
    }

    /**
     * Clears the memtable after flushing.
     */
    public void clear() {
        partitions.clear();
        sizeBytes = 0;
    }

    /**
     * Returns approximate size in bytes.
     */
    public long getSizeBytes() {
        return sizeBytes;
    }

    /**
     * Checks if memtable should be flushed.
     */
    public boolean shouldFlush(long maxSizeBytes) {
        return sizeBytes >= maxSizeBytes;
    }

    /**
     * Estimates cell size in bytes (simplified).
     */
    private long estimateCellSize(Cell cell) {
        long size = 0;
        if (cell.getColumnName() != null) size += cell.getColumnName().length() * 2; // UTF-16
        if (cell.getValue() != null) size += cell.getValue().length() * 2;
        size += 16; // timestamp (8) + overhead (8)
        return size;
    }

    /**
     * Estimates tombstone size in bytes (simplified).
     */
    private long estimateTombstoneSize(String columnName) {
        return columnName.length() * 2 + 16; // column name + timestamp + overhead
    }
}

