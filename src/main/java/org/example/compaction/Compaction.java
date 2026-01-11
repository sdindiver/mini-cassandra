package org.example.compaction;

import org.example.model.Cell;
import org.example.model.Partition;
import org.example.model.Row;
import org.example.storage.SSTable;

import java.util.*;

/**
 * Compaction - merges SSTables and purges old tombstones.
 * 
 * Compaction Strategy: Size-Tiered Compaction
 * - Merges SSTables when count exceeds threshold
 * - Merges overlapping partitions
 * - Purges tombstones older than GC grace period
 * - Reduces number of SSTables for better read performance
 */
public class Compaction {
    private final long gcGracePeriodMs; // Grace period for tombstone purging (default: 1 day)
    private final int compactionThreshold; // Number of SSTables before compaction triggers (default: 4)

    public Compaction(long gcGracePeriodMs, int compactionThreshold) {
        this.gcGracePeriodMs = gcGracePeriodMs;
        this.compactionThreshold = compactionThreshold;
    }

    public Compaction() {
        // Default: 1 day GC grace period, compact when 4+ SSTables
        this(86400000L, 4); // 86400000 ms = 1 day
    }

    /**
     * Compacts multiple SSTables into a single merged SSTable.
     * - Merges all partitions from all SSTables
     * - Resolves conflicts (latest timestamp wins)
     * - Purges old tombstones (older than GC grace period)
     * - Removes rows/partitions that are fully deleted
     * 
     * @param sstables List of SSTables to compact
     * @param sstableId ID for the new merged SSTable
     * @return New merged SSTable
     */
    public SSTable compact(List<SSTable> sstables, String sstableId) {
        if (sstables.isEmpty()) {
            return null;
        }

        long currentTime = System.currentTimeMillis();
        long tombstoneThreshold = currentTime - gcGracePeriodMs;

        System.out.println(String.format("[Compaction] Compacting %d SSTables into %s (GC grace: %d ms)", 
                sstables.size(), sstableId, gcGracePeriodMs));

        // Collect all unique partition keys from all SSTables
        Set<String> allPartitionKeys = new HashSet<>();
        for (SSTable sstable : sstables) {
            for (String partitionKey : sstable.getAllPartitionKeys()) {
                allPartitionKeys.add(partitionKey);
            }
        }

        // Merge all partitions
        Map<String, Partition> mergedPartitions = new HashMap<>();
        int totalRows = 0;
        int purgedTombstones = 0;
        int purgedRows = 0;

        for (String partitionKey : allPartitionKeys) {
            // Merge partition from all SSTables
            Partition mergedPartition = new Partition(partitionKey);

            // Read partition from each SSTable and merge (newest to oldest)
            // Note: sstables list is already ordered newest to oldest
            for (SSTable sstable : sstables) {
                Partition partition = sstable.readPartition(partitionKey);
                if (partition != null) {
                    mergedPartition.merge(partition); // Merges rows, keeps latest timestamps
                }
            }

            // Purge old tombstones and remove fully deleted rows
            Map<String, Row> rows = mergedPartition.getRows();
            List<String> rowsToRemove = new ArrayList<>();
            
            for (Map.Entry<String, Row> entry : rows.entrySet()) {
                Row row = entry.getValue();
                
                // Purge old tombstones from this row
                int purgedInRow = row.purgeOldTombstones(tombstoneThreshold);
                purgedTombstones += purgedInRow;
                
                // Check if row is fully deleted after purging
                if (isRowFullyDeleted(row)) {
                    rowsToRemove.add(entry.getKey());
                    purgedRows++;
                } else {
                    totalRows++;
                }
            }

            // Remove fully deleted rows
            for (String rowKey : rowsToRemove) {
                rows.remove(rowKey);
            }

            // Only add partition if it has rows
            if (!rows.isEmpty()) {
                mergedPartitions.put(partitionKey, mergedPartition);
            }
        }

        System.out.println(String.format("[Compaction] Merged %d partitions, %d rows, purged %d tombstones, %d fully-deleted rows", 
                mergedPartitions.size(), totalRows, purgedTombstones, purgedRows));

        // Create new merged SSTable
        return new SSTable(sstableId, mergedPartitions);
    }


    /**
     * Checks if a row is fully deleted (all cells are tombstones).
     */
    private boolean isRowFullyDeleted(Row row) {
        Map<String, Cell> allCells = row.getAllCellsIncludingTombstones();
        if (allCells.isEmpty()) {
            return true;
        }
        
        // If all cells are tombstones, row is fully deleted
        for (Cell cell : allCells.values()) {
            if (!cell.isTombstone()) {
                return false; // Has at least one non-tombstone cell
            }
        }
        return true; // All cells are tombstones
    }


    /**
     * Checks if compaction should be triggered based on SSTable count.
     */
    public boolean shouldCompact(int sstableCount) {
        return sstableCount >= compactionThreshold;
    }

    public long getGcGracePeriodMs() {
        return gcGracePeriodMs;
    }

    public int getCompactionThreshold() {
        return compactionThreshold;
    }
}

