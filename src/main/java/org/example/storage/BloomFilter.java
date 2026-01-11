package org.example.storage;

import java.util.BitSet;
import java.util.Random;

/**
 * BloomFilter - probabilistic data structure for fast membership testing.
 * 
 * In real Cassandra, BloomFilters are used to quickly check if a partition
 * might exist in an SSTable before performing an expensive disk read.
 * 
 * Characteristics:
 * - Fast: O(k) where k is number of hash functions (typically 3-5)
 * - Space-efficient: Small bit array
 * - False positives: May say "exists" when it doesn't (can never say "not exists" when it does)
 * - No false negatives: If it says "not exists", it definitely doesn't exist
 * 
 * Use case: Skip SSTable reads if bloom filter says partition doesn't exist
 */
public class BloomFilter {
    private final BitSet bits;
    private final int bitSetSize;
    private final int hashFunctionCount;
    private final Random random;

    /**
     * Creates a BloomFilter with optimal size based on expected number of elements.
     * 
     * @param expectedElements Expected number of elements to store
     * @param falsePositiveRate Desired false positive rate (e.g., 0.01 = 1%)
     */
    public BloomFilter(int expectedElements, double falsePositiveRate) {
        // Optimal bit set size: m = -(n * ln(p)) / (ln(2)^2)
        // where n = expected elements, p = false positive rate
        this.bitSetSize = (int) Math.ceil(-(expectedElements * Math.log(falsePositiveRate)) / (Math.log(2) * Math.log(2)));
        
        // Optimal number of hash functions: k = (m/n) * ln(2)
        this.hashFunctionCount = Math.max(1, (int) Math.ceil((bitSetSize / (double) expectedElements) * Math.log(2)));
        
        this.bits = new BitSet(bitSetSize);
        this.random = new Random(42); // Fixed seed for deterministic hashing

        System.out.println(String.format("[BloomFilter] Created: size=%d bits, hashFunctions=%d, expectedElements=%d, FPR=%.2f%%",
                bitSetSize, hashFunctionCount, expectedElements, falsePositiveRate * 100));
    }

    /**
     * Creates a BloomFilter with default settings (1% false positive rate).
     */
    public BloomFilter(int expectedElements) {
        this(expectedElements, 0.01); // 1% false positive rate
    }

    /**
     * Adds an element to the bloom filter.
     * 
     * @param element The element to add (typically partition key)
     */
    public void add(String element) {
        // Use multiple hash functions to set bits
        for (int i = 0; i < hashFunctionCount; i++) {
            int hash = hash(element, i);
            bits.set(Math.abs(hash % bitSetSize), true);
        }
    }

    /**
     * Checks if an element might be in the bloom filter.
     * 
     * @param element The element to check
     * @return true if element MIGHT exist (false positives possible)
     *         false if element DEFINITELY doesn't exist (no false negatives)
     */
    public boolean mightContain(String element) {
        // Check if all hash positions are set
        for (int i = 0; i < hashFunctionCount; i++) {
            int hash = hash(element, i);
            int position = Math.abs(hash % bitSetSize);
            if (!bits.get(position)) {
                return false; // Definitely not in set (no false negatives)
            }
        }
        return true; // Might be in set (possible false positive)
    }

    /**
     * Hashes an element with a given seed/index.
     * Uses simple hash function for educational purposes.
     * Real Cassandra uses optimized hash functions.
     */
    private int hash(String element, int seed) {
        int hash = seed;
        for (int i = 0; i < element.length(); i++) {
            hash = hash * 31 + element.charAt(i);
            hash = hash ^ (hash >>> 16); // Mix bits
        }
        return hash;
    }

    /**
     * Returns the approximate number of bits set (for statistics).
     */
    public int getBitCount() {
        return bits.cardinality();
    }

    public int getBitSetSize() {
        return bitSetSize;
    }

    public int getHashFunctionCount() {
        return hashFunctionCount;
    }

    /**
     * Clears the bloom filter (removes all elements).
     */
    public void clear() {
        bits.clear();
    }

    @Override
    public String toString() {
        double fillRatio = (double) bits.cardinality() / bitSetSize;
        return String.format("BloomFilter{bitsSet=%d/%d (%.2f%%), hashFunctions=%d}",
                bits.cardinality(), bitSetSize, fillRatio * 100, hashFunctionCount);
    }
}

