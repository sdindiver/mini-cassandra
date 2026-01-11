# SSTable Merging - Current Implementation

## ✅ What EXISTS: Read-Time Merging

**Yes, SSTable merging code exists**, but only during **reads**. Here's where it happens:

### 1. **ColumnFamilyStore.readPartition()** - Main Merging Logic

```java
// Location: src/main/java/org/example/store/ColumnFamilyStore.java (lines 62-80)

public Partition readPartition(String partitionKey) {
    Partition mergedPartition = new Partition(partitionKey);

    // Step 1: Merge from memtable (latest writes)
    Partition memtablePartition = memtable.readPartition(partitionKey);
    if (memtablePartition != null) {
        mergedPartition.merge(memtablePartition);
    }

    // Step 2: Merge from ALL SSTables (newest to oldest)
    for (SSTable sstable : sstables) {
        Partition sstablePartition = sstable.readPartition(partitionKey);
        if (sstablePartition != null) {
            mergedPartition.merge(sstablePartition);
        }
    }

    return mergedPartition.getRows().isEmpty() ? null : mergedPartition;
}
```

**How it works:**
1. Creates empty merged partition
2. Merges memtable first (has latest writes)
3. Iterates through all SSTables (newest to oldest)
4. Merges each SSTable's partition into the merged result
5. Returns final merged partition

### 2. **Partition.merge()** - Partition-Level Merging

```java
// Location: src/main/java/org/example/model/Partition.java (lines 57-66)

public void merge(Partition other) {
    for (Map.Entry<String, Row> entry : other.rows.entrySet()) {
        Row existingRow = rows.get(entry.getKey());
        if (existingRow == null) {
            rows.put(entry.getKey(), entry.getValue());
        } else {
            existingRow.merge(entry.getValue());  // Merge rows
        }
    }
}
```

**How it works:**
- Merges rows from another partition
- If row doesn't exist, adds it
- If row exists, merges cells (row-level merge)

### 3. **Row.merge()** - Row-Level Merging

```java
// Location: src/main/java/org/example/model/Row.java (lines 62-66)

public void merge(Row other) {
    for (Cell cell : other.cells.values()) {
        addCell(cell);  // Keeps latest timestamp
    }
}
```

**How it works:**
- Merges cells from another row
- Uses `addCell()` which keeps the cell with latest timestamp
- Latest timestamp wins (conflict resolution)

### 4. **Cell-Level Timestamp Resolution**

```java
// Location: src/main/java/org/example/model/Row.java (lines 25-30)

public void addCell(Cell cell) {
    Cell existingCell = cells.get(cell.getColumnName());
    if (existingCell == null || cell.getTimestamp() > existingCell.getTimestamp()) {
        cells.put(cell.getColumnName(), cell);  // Latest timestamp wins
    }
}
```

**How it works:**
- If cell doesn't exist, adds it
- If cell exists, compares timestamps
- Keeps the cell with the **latest timestamp**

## ❌ What's MISSING: Compaction (Background Merging)

**No compaction code exists**. In real Cassandra, compaction is crucial:

### What Compaction Does in Real Cassandra:

1. **Merges Multiple SSTables** into fewer SSTables
   - Reduces number of SSTables (faster reads)
   - Combines overlapping data
   - Removes duplicate/obsolete data

2. **Removes Tombstones** after GC grace period
   - Tombstones older than GC grace seconds are purged
   - Frees up disk space

3. **Improves Read Performance**
   - Fewer SSTables = fewer files to read
   - Less merging needed during reads

4. **Types of Compaction in Real Cassandra:**
   - **Size-Tiered Compaction**: Merges SSTables of similar size
   - **Leveled Compaction**: Maintains SSTables in levels
   - **Time-Window Compaction**: For time-series data

### Current Behavior:

```
Without Compaction:
  - SSTable 1: partition A, B
  - SSTable 2: partition A, C  (A overlaps!)
  - SSTable 3: partition B, D
  - SSTable 4: partition A, E  (A overlaps again!)

Read partition A:
  - Must read from SSTable 1, 2, 4
  - Merge all three in memory
  - Slower as more SSTables accumulate
```

```
With Compaction (ideal):
  - SSTable 1: partition A, B, C, D, E (merged)
  
Read partition A:
  - Read from single SSTable 1
  - Much faster!
```

## Current Merging Flow

```
Read Request
    ↓
ColumnFamilyStore.readPartition()
    ↓
    ├─→ Read from Memtable
    │   └─→ Partition.merge() ←──┐
    │                             │
    ├─→ Read from SSTable 1      │
    │   └─→ Partition.merge() ←──┤
    │                             │
    ├─→ Read from SSTable 2      │
    │   └─→ Partition.merge() ←──┤
    │                             │
    └─→ Read from SSTable N      │
        └─→ Partition.merge() ←──┘
                                  │
            For each row:         │
            └─→ Row.merge()       │
                                  │
            For each cell:        │
            └─→ addCell() ────────┘
                (latest timestamp wins)
```

## Example: How Merging Works

### Scenario:
- **Memtable**: `name="Alice_v3"` (timestamp=300)
- **SSTable 1**: `name="Alice_v1"` (timestamp=100), `email="alice@old.com"` (timestamp=50)
- **SSTable 2**: `name="Alice_v2"` (timestamp=200), `age="30"` (timestamp=150)

### Read Process:

```java
1. Start with empty merged partition

2. Merge memtable:
   - name="Alice_v3" (timestamp=300) ✓

3. Merge SSTable 1:
   - name="Alice_v1" (timestamp=100) → SKIP (300 > 100)
   - email="alice@old.com" (timestamp=50) ✓

4. Merge SSTable 2:
   - name="Alice_v2" (timestamp=200) → SKIP (300 > 200)
   - age="30" (timestamp=150) ✓

5. Final result:
   - name="Alice_v3" (from memtable, latest)
   - email="alice@old.com" (from SSTable 1)
   - age="30" (from SSTable 2)
```

## Key Points

### ✅ What Works:
- **Read-time merging**: All SSTables merged during reads
- **Timestamp resolution**: Latest timestamp wins
- **Tombstone handling**: Tombstones filtered during read
- **Multi-level merging**: Partition → Row → Cell

### ❌ What's Missing:
- **Compaction**: No background merging of SSTables
- **Tombstone purging**: No GC grace period cleanup
- **SSTable optimization**: SSTables never get consolidated
- **Performance**: More SSTables = slower reads (must merge all)

## Summary

**Yes, SSTable merging code exists**, but it's **read-time only**:

1. ✅ **Read-time merging**: `ColumnFamilyStore.readPartition()` merges memtable + all SSTables
2. ✅ **Partition merging**: `Partition.merge()` merges partitions
3. ✅ **Row merging**: `Row.merge()` merges rows
4. ✅ **Cell resolution**: Latest timestamp wins
5. ❌ **No compaction**: SSTables never merged permanently
6. ❌ **No tombstone purging**: Tombstones never removed
7. ❌ **No optimization**: SSTables accumulate indefinitely

In real Cassandra, compaction runs in the background to merge SSTables and improve performance. Our simplified implementation only does read-time merging, which works but becomes slower as more SSTables accumulate.

