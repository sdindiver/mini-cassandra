package org.example.storage;

import org.example.model.Partition;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * SSTable (Sorted String Table) - immutable on-disk storage (simulated in-memory).
 * Created when memtable is flushed.
 * Multiple SSTables can exist and are merged during reads.
 * In real Cassandra, SSTables are stored on disk, but here we simulate with in-memory map.
 * 
 * Includes a BloomFilter for fast partition existence checks, avoiding expensive
 * reads when a partition doesn't exist in this SSTable.
 */
public class SSTable {
    private final String id;
    private final long createdAt;
    // Map from partition key to Partition (immutable after creation)
    private final Map<String, Partition> partitions;
    // BloomFilter for fast partition existence checks
    private final BloomFilter bloomFilter;

    public SSTable(String id, Map<String, Partition> partitions) {
        this.id = id;
        this.createdAt = System.currentTimeMillis();
        this.partitions = new HashMap<>(partitions); // Make immutable copy
        
        // Build bloom filter with all partition keys
        int expectedElements = Math.max(1, partitions.size());
        this.bloomFilter = new BloomFilter(expectedElements, 0.01); // 1% false positive rate
        
        // Add all partition keys to bloom filter
        for (String partitionKey : partitions.keySet()) {
            bloomFilter.add(partitionKey);
        }
    }

    /**
     * Reads a partition from this SSTable.
     * Uses bloom filter to quickly skip SSTables that don't contain the partition.
     * Returns null if partition doesn't exist.
     */
    public Partition readPartition(String partitionKey) {
        // Quick check: if bloom filter says partition doesn't exist, skip this SSTable
        if (!bloomFilter.mightContain(partitionKey)) {
            return null; // Bloom filter says definitely not here (no false negatives)
        }

        // Bloom filter says partition might exist (check actual data)
        Partition partition = partitions.get(partitionKey);
        if (partition == null) {
            // False positive: bloom filter said "might exist" but it doesn't
            return null;
        }
        
        // Return a copy to maintain immutability
        Partition copy = new Partition(partitionKey);
        copy.merge(partition);
        return copy;
    }

    /**
     * Checks if this SSTable contains the given partition.
     * Uses bloom filter for fast check.
     */
    public boolean containsPartition(String partitionKey) {
        // Quick bloom filter check first
        if (!bloomFilter.mightContain(partitionKey)) {
            return false; // Definitely not here
        }
        // Bloom filter says might exist, check actual data
        return partitions.containsKey(partitionKey);
    }

    /**
     * Checks if partition might exist using bloom filter only (fast check).
     * Use this for quick filtering before actual read.
     * 
     * @return true if partition MIGHT exist (false positives possible)
     *         false if partition DEFINITELY doesn't exist (no false negatives)
     */
    public boolean mightContainPartition(String partitionKey) {
        return bloomFilter.mightContain(partitionKey);
    }

    public String getId() {
        return id;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns number of partitions in this SSTable.
     */
    public int getPartitionCount() {
        return partitions.size();
    }

    /**
     * Returns all partition keys in this SSTable (used for compaction).
     */
    public Set<String> getAllPartitionKeys() {
        return new HashSet<>(partitions.keySet());
    }

    public BloomFilter getBloomFilter() {
        return bloomFilter;
    }

    @Override
    public String toString() {
        return String.format("SSTable{id='%s', partitions=%d, createdAt=%d, bloomFilter=%s}", 
                id, partitions.size(), createdAt, bloomFilter);
    }
}

