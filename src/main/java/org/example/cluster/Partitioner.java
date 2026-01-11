package org.example.cluster;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Partitioner - maps partition keys to tokens using consistent hashing.
 * Uses a token ring for distributing data across nodes.
 * Implements a simplified version of Cassandra's Murmur3Partitioner.
 */
public class Partitioner {
    private final SortedMap<Long, Integer> tokenRing; // token -> node index

    public Partitioner() {
        this.tokenRing = new TreeMap<>();
    }

    /**
     * Adds a node to the token ring.
     * In real Cassandra, each node gets multiple tokens for better distribution.
     * Here we simplify: each node gets one token.
     */
    public void addNode(int nodeIndex, long token) {
        tokenRing.put(token, nodeIndex);
    }

    /**
     * Removes a node from the token ring.
     */
    public void removeNode(int nodeIndex) {
        tokenRing.entrySet().removeIf(entry -> entry.getValue().equals(nodeIndex));
    }

    /**
     * Maps a partition key to a token.
     * Uses simplified hashing (in real Cassandra, uses Murmur3).
     */
    public long getToken(String partitionKey) {
        ByteBuffer buffer = ByteBuffer.wrap(partitionKey.getBytes(StandardCharsets.UTF_8));
        return hash(buffer);
    }

    /**
     * Gets the node index responsible for a token.
     * Uses consistent hashing: finds the first node with token >= partition token.
     */
    public int getNodeForToken(long token) {
        if (tokenRing.isEmpty()) {
            throw new IllegalStateException("No nodes in token ring");
        }

        // Find first node with token >= partition token
        SortedMap<Long, Integer> tailMap = tokenRing.tailMap(token);
        if (!tailMap.isEmpty()) {
            return tailMap.get(tailMap.firstKey());
        }

        // Wrap around: return first node in ring
        return tokenRing.get(tokenRing.firstKey());
    }

    /**
     * Gets the node index responsible for a partition key.
     */
    public int getNodeForPartition(String partitionKey) {
        long token = getToken(partitionKey);
        return getNodeForToken(token);
    }

    /**
     * Gets replica nodes for a partition key (replication factor).
     * Returns the primary node and N-1 next nodes in the ring.
     */
    public List<Integer> getReplicaNodes(String partitionKey, int replicationFactor) {
        long token = getToken(partitionKey);
        List<Integer> replicas = new ArrayList<>();

        if (tokenRing.isEmpty()) {
            return replicas;
        }

        // Start from the primary node
        int primaryNode = getNodeForToken(token);
        replicas.add(primaryNode);

        // Get next N-1 nodes in the ring
        List<Long> sortedTokens = new ArrayList<>(tokenRing.keySet());
        int primaryIndex = sortedTokens.indexOf(findTokenForNode(primaryNode));

        for (int i = 1; i < replicationFactor; i++) {
            int nextIndex = (primaryIndex + i) % sortedTokens.size();
            long nextToken = sortedTokens.get(nextIndex);
            int nextNode = tokenRing.get(nextToken);
            if (!replicas.contains(nextNode)) {
                replicas.add(nextNode);
            }
        }

        return replicas;
    }

    /**
     * Finds the token for a given node index.
     */
    private long findTokenForNode(int nodeIndex) {
        for (Map.Entry<Long, Integer> entry : tokenRing.entrySet()) {
            if (entry.getValue().equals(nodeIndex)) {
                return entry.getKey();
            }
        }
        throw new IllegalArgumentException("Node not found: " + nodeIndex);
    }

    /**
     * Simplified hash function (Murmur3-like).
     * In real Cassandra, uses optimized Murmur3 implementation.
     */
    private long hash(ByteBuffer buffer) {
        long hash = 0xcbf29ce484222325L; // FNV offset basis
        
        while (buffer.hasRemaining()) {
            hash ^= buffer.get() & 0xFF;
            hash *= 0x100000001b3L; // FNV prime
        }

        // Ensure positive value
        return Math.abs(hash);
    }
}

