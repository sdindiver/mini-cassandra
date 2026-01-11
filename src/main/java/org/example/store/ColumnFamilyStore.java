package org.example.store;

import org.example.compaction.Compaction;
import org.example.model.Cell;
import org.example.model.Partition;
import org.example.storage.Memtable;
import org.example.storage.SSTable;

import java.util.*;

/**
 * ColumnFamilyStore (CFS) - manages data for a single ColumnFamily.
 * Coordinates between memtable and SSTables.
 * Handles flush operations and read path merging.
 */
public class ColumnFamilyStore {
    private final String columnFamilyName;
    private Memtable memtable;
    private final List<SSTable> sstables; // Ordered from newest to oldest
    private final long maxMemtableSizeBytes;
    private int nextSSTableId;
    private final Compaction compaction;

    public ColumnFamilyStore(String columnFamilyName, long maxMemtableSizeBytes) {
        this(columnFamilyName, maxMemtableSizeBytes, new Compaction()); // Default compaction
    }

    public ColumnFamilyStore(String columnFamilyName, long maxMemtableSizeBytes, Compaction compaction) {
        this.columnFamilyName = columnFamilyName;
        this.memtable = new Memtable();
        this.sstables = new ArrayList<>();
        this.maxMemtableSizeBytes = maxMemtableSizeBytes;
        this.nextSSTableId = 1;
        this.compaction = compaction;
    }

    /**
     * Writes a cell to this column family.
     * Writes go to memtable first.
     */
    public void write(String partitionKey, String rowKey, Cell cell) {
        memtable.write(partitionKey, rowKey, cell);
        
        // Check if memtable should be flushed
        if (memtable.shouldFlush(maxMemtableSizeBytes)) {
            flush();
        }
    }

    /**
     * Deletes a column by creating a tombstone.
     */
    public void delete(String partitionKey, String rowKey, String columnName, long timestamp) {
        memtable.delete(partitionKey, rowKey, columnName, timestamp);
        
        // Check if memtable should be flushed
        if (memtable.shouldFlush(maxMemtableSizeBytes)) {
            flush();
        }
    }

    /**
     * Reads a partition using the read path:
     * 1. Read from memtable (latest writes)
     * 2. Read from all SSTables (newest to oldest)
     *    - Uses BloomFilter to quickly skip SSTables that don't contain the partition
     *    - Only reads from SSTables where bloom filter says partition might exist
     * 3. Merge all results, keeping latest timestamps
     * 4. Apply tombstone filtering
     */
    public Partition readPartition(String partitionKey) {
        Partition mergedPartition = new Partition(partitionKey);

        // Read from memtable first (has the latest writes)
        Partition memtablePartition = memtable.readPartition(partitionKey);
        if (memtablePartition != null) {
            mergedPartition.merge(memtablePartition);
        }

        // Read from all SSTables (newest to oldest, so newer data overwrites older)
        // BloomFilter optimization: readPartition() uses bloom filter internally
        // to quickly skip SSTables that don't contain this partition
        for (SSTable sstable : sstables) {
            Partition sstablePartition = sstable.readPartition(partitionKey);
            if (sstablePartition != null) {
                mergedPartition.merge(sstablePartition);
            }
        }

        return mergedPartition.getRows().isEmpty() ? null : mergedPartition;
    }

    /**
     * Flushes memtable to a new SSTable.
     * Creates immutable SSTable and clears memtable.
     * Triggers compaction if SSTable count exceeds threshold.
     */
    public void flush() {
        Map<String, Partition> partitions = memtable.getAllPartitions();
        if (partitions.isEmpty()) {
            return; // Nothing to flush
        }

        String sstableId = String.format("%s-%d", columnFamilyName, nextSSTableId++);
        SSTable sstable = new SSTable(sstableId, partitions);
        sstables.add(0, sstable); // Add to beginning (newest first)

        memtable.clear();
        
        System.out.println(String.format("[CFS %s] Flushed memtable to SSTable %s with %d partitions", 
                columnFamilyName, sstableId, partitions.size()));

        // Check if compaction should be triggered
        if (compaction.shouldCompact(sstables.size())) {
            triggerCompaction();
        }
    }

    /**
     * Manually triggers flush (useful for testing/demonstration).
     */
    public void forceFlush() {
        flush();
    }

    /**
     * Triggers compaction of SSTables.
     * Merges multiple SSTables into one, purges old tombstones, and removes deleted data.
     * Compacts all SSTables (can be enhanced to use size-tiered strategy).
     */
    public void triggerCompaction() {
        if (sstables.size() < 2) {
            System.out.println(String.format("[CFS %s] Not enough SSTables to compact (need 2+, have %d)", 
                    columnFamilyName, sstables.size()));
            return;
        }

        System.out.println(String.format("[CFS %s] Triggering compaction of %d SSTables...", 
                columnFamilyName, sstables.size()));

        // Compact all SSTables (size-tiered: merge all when threshold reached)
        String compactedSSTableId = String.format("%s-compacted-%d", columnFamilyName, nextSSTableId++);
        SSTable compactedSSTable = compaction.compact(sstables, compactedSSTableId);

        if (compactedSSTable != null && compactedSSTable.getPartitionCount() > 0) {
            // Replace all old SSTables with new compacted one
            int oldSSTableCount = sstables.size();
            sstables.clear();
            sstables.add(compactedSSTable);
            
            System.out.println(String.format("[CFS %s] Compaction complete: %d SSTables → 1 SSTable", 
                    columnFamilyName, oldSSTableCount));
        } else {
            System.out.println(String.format("[CFS %s] Compaction produced empty SSTable (all data was deleted/tombstones)", 
                    columnFamilyName));
            // All data was purged, clear SSTables
            sstables.clear();
        }
    }

    /**
     * Manually triggers compaction (useful for testing/demonstration).
     */
    public void forceCompaction() {
        triggerCompaction();
    }

    public String getColumnFamilyName() {
        return columnFamilyName;
    }

    public Memtable getMemtable() {
        return memtable;
    }

    public List<SSTable> getSSTables() {
        return new ArrayList<>(sstables);
    }

    public Compaction getCompaction() {
        return compaction;
    }

    @Override
    public String toString() {
        return String.format("ColumnFamilyStore{name='%s', memtableSize=%d, sstables=%d}", 
                columnFamilyName, memtable.getSizeBytes(), sstables.size());
    }
}

