package org.example.cluster;

import org.example.model.Cell;
import org.example.model.Partition;
import org.example.store.ColumnFamilyStore;

import java.util.HashMap;
import java.util.Map;

/**
 * Node - represents a single Cassandra node in the cluster.
 * Each node has multiple ColumnFamilyStores (one per column family).
 * Handles reads and writes for partitions stored locally.
 */
public class Node {
    private final int nodeId;
    private final long token;
    // Map from column family name to ColumnFamilyStore
    private final Map<String, ColumnFamilyStore> columnFamilyStores;

    public Node(int nodeId, long token) {
        this.nodeId = nodeId;
        this.token = token;
        this.columnFamilyStores = new HashMap<>();
    }

    /**
     * Creates or gets a ColumnFamilyStore for the given column family.
     */
    public ColumnFamilyStore getOrCreateColumnFamilyStore(String columnFamilyName, long maxMemtableSizeBytes) {
        return columnFamilyStores.computeIfAbsent(columnFamilyName, 
                name -> new ColumnFamilyStore(name, maxMemtableSizeBytes));
    }

    /**
     * Gets an existing ColumnFamilyStore.
     * Returns null if it doesn't exist.
     */
    public ColumnFamilyStore getColumnFamilyStore(String columnFamilyName) {
        return columnFamilyStores.get(columnFamilyName);
    }

    /**
     * Writes a cell to this node.
     * Returns true if successful.
     */
    public boolean write(String columnFamilyName, String partitionKey, String rowKey, Cell cell, long maxMemtableSizeBytes) {
        ColumnFamilyStore cfs = getOrCreateColumnFamilyStore(columnFamilyName, maxMemtableSizeBytes);
        cfs.write(partitionKey, rowKey, cell);
        return true;
    }

    /**
     * Deletes a column by creating a tombstone.
     */
    public boolean delete(String columnFamilyName, String partitionKey, String rowKey, String columnName, long timestamp, long maxMemtableSizeBytes) {
        ColumnFamilyStore cfs = getOrCreateColumnFamilyStore(columnFamilyName, maxMemtableSizeBytes);
        cfs.delete(partitionKey, rowKey, columnName, timestamp);
        return true;
    }

    /**
     * Reads a partition from this node.
     * Returns null if partition doesn't exist.
     */
    public Partition readPartition(String columnFamilyName, String partitionKey) {
        ColumnFamilyStore cfs = getColumnFamilyStore(columnFamilyName);
        if (cfs == null) {
            return null;
        }
        return cfs.readPartition(partitionKey);
    }

    /**
     * Forces flush of all column families (useful for testing).
     */
    public void flushAll() {
        for (ColumnFamilyStore cfs : columnFamilyStores.values()) {
            cfs.forceFlush();
        }
    }

    public int getNodeId() {
        return nodeId;
    }

    public long getToken() {
        return token;
    }

    public Map<String, ColumnFamilyStore> getColumnFamilyStores() {
        return new HashMap<>(columnFamilyStores);
    }

    @Override
    public String toString() {
        return String.format("Node{id=%d, token=%d, cfs=%d}", nodeId, token, columnFamilyStores.size());
    }
}

