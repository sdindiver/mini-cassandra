package org.example.cluster;

import org.example.model.Cell;
import org.example.model.Partition;
import org.example.model.Row;

import java.util.ArrayList;
import java.util.List;

/**
 * Coordinator - handles client requests and coordinates reads/writes across nodes.
 * In Cassandra, any node can act as a coordinator.
 * 
 * Responsibilities:
 * - Receives client requests
 * - Determines which nodes store the data (using partitioner)
 * - Sends requests to replica nodes
 * - Merges results from multiple replicas (latest timestamp wins)
 * - Returns final result to client
 */
public class Coordinator {
    private final Partitioner partitioner;
    private final List<Node> nodes;
    private final int replicationFactor;
    private final long maxMemtableSizeBytes;

    public Coordinator(Partitioner partitioner, List<Node> nodes, int replicationFactor, long maxMemtableSizeBytes) {
        this.partitioner = partitioner;
        this.nodes = new ArrayList<>(nodes);
        this.replicationFactor = replicationFactor;
        this.maxMemtableSizeBytes = maxMemtableSizeBytes;
    }

    /**
     * Writes data to all replica nodes.
     * Uses simple quorum: writes to all replicas (simplified consistency).
     */
    public boolean write(String columnFamilyName, String partitionKey, String rowKey, String columnName, String value, long timestamp) {
        Cell cell = new Cell(columnName, value, timestamp);
        
        // Get replica nodes for this partition
        List<Integer> replicaNodeIndices = partitioner.getReplicaNodes(partitionKey, replicationFactor);
        
        boolean success = true;
        for (int nodeIndex : replicaNodeIndices) {
            Node node = nodes.get(nodeIndex);
            boolean nodeSuccess = node.write(columnFamilyName, partitionKey, rowKey, cell, maxMemtableSizeBytes);
            if (!nodeSuccess) {
                success = false;
            }
        }
        
        System.out.println(String.format("[Coordinator] Write %s.%s.%s.%s to %d replicas (success=%s)", 
                columnFamilyName, partitionKey, rowKey, columnName, replicaNodeIndices.size(), success));
        
        return success;
    }

    /**
     * Deletes a column by creating tombstones on all replica nodes.
     */
    public boolean delete(String columnFamilyName, String partitionKey, String rowKey, String columnName, long timestamp) {
        // Get replica nodes for this partition
        List<Integer> replicaNodeIndices = partitioner.getReplicaNodes(partitionKey, replicationFactor);
        
        boolean success = true;
        for (int nodeIndex : replicaNodeIndices) {
            Node node = nodes.get(nodeIndex);
            boolean nodeSuccess = node.delete(columnFamilyName, partitionKey, rowKey, columnName, timestamp, maxMemtableSizeBytes);
            if (!nodeSuccess) {
                success = false;
            }
        }
        
        System.out.println(String.format("[Coordinator] Delete %s.%s.%s.%s from %d replicas (success=%s)", 
                columnFamilyName, partitionKey, rowKey, columnName, replicaNodeIndices.size(), success));
        
        return success;
    }

    /**
     * Reads data from replica nodes and merges results.
     * Reads from all replicas and merges using latest timestamp wins.
     * In real Cassandra, uses consistency levels (ONE, QUORUM, ALL, etc.).
     * Here we simplify: read from all replicas and merge.
     */
    public Row read(String columnFamilyName, String partitionKey, String rowKey) {
        // Get replica nodes for this partition
        List<Integer> replicaNodeIndices = partitioner.getReplicaNodes(partitionKey, replicationFactor);
        
        // Read from all replicas
        Partition mergedPartition = new Partition(partitionKey);
        
        for (int nodeIndex : replicaNodeIndices) {
            Node node = nodes.get(nodeIndex);
            Partition partition = node.readPartition(columnFamilyName, partitionKey);
            if (partition != null) {
                mergedPartition.merge(partition);
            }
        }
        
        // Get the requested row from merged partition
        Row row = mergedPartition.readRow(rowKey);
        
        System.out.println(String.format("[Coordinator] Read %s.%s.%s from %d replicas", 
                columnFamilyName, partitionKey, rowKey, replicaNodeIndices.size()));
        
        return row;
    }

    /**
     * Reads an entire partition (all rows).
     */
    public Partition readPartition(String columnFamilyName, String partitionKey) {
        // Get replica nodes for this partition
        List<Integer> replicaNodeIndices = partitioner.getReplicaNodes(partitionKey, replicationFactor);
        
        // Read from all replicas and merge
        Partition mergedPartition = new Partition(partitionKey);
        
        for (int nodeIndex : replicaNodeIndices) {
            Node node = nodes.get(nodeIndex);
            Partition partition = node.readPartition(columnFamilyName, partitionKey);
            if (partition != null) {
                mergedPartition.merge(partition);
            }
        }
        
        System.out.println(String.format("[Coordinator] Read partition %s.%s from %d replicas", 
                columnFamilyName, partitionKey, replicaNodeIndices.size()));
        
        return mergedPartition.getRows().isEmpty() ? null : mergedPartition;
    }

    /**
     * Forces flush on all nodes (useful for testing/demonstration).
     */
    public void flushAll() {
        System.out.println("[Coordinator] Flushing all nodes...");
        for (Node node : nodes) {
            node.flushAll();
        }
    }

    public int getReplicationFactor() {
        return replicationFactor;
    }

    public int getNodeCount() {
        return nodes.size();
    }
}

