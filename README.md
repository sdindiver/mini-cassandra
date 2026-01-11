# Mini-Cassandra

A full-fledged educational implementation of Apache Cassandra's core concepts in Java. This is a simplified, single-threaded LLD (Low-Level Design) that demonstrates all major Cassandra architectural patterns.

## 📚 Concepts Included

### ✅ Core Components

1. **ColumnFamily / ColumnFamilyStore**
   - Manages data for a single column family
   - Coordinates between memtable and SSTables
   - Handles flush operations and read path merging

2. **Partition**
   - Basic unit of data distribution
   - Contains multiple rows keyed by row key
   - Supports merging from multiple sources (memtable + SSTables)

3. **Row**
   - Collection of cells (column values) within a partition
   - Latest timestamp wins for conflict resolution
   - Supports tombstone filtering

4. **Cell**
   - Single column value with timestamp
   - Supports tombstone markers for deletions
   - Immutable once created

5. **Memtable**
   - In-memory write buffer
   - All writes go to memtable first
   - Automatically flushed to SSTable when size threshold is reached

6. **SSTable (Sorted String Table)**
   - Immutable storage structure (simulated in-memory)
   - Created when memtable is flushed
   - Multiple SSTables can exist and are merged during reads

7. **Tombstones**
   - Deletion markers for columns
   - Filtered out during read path
   - Enables eventual consistency with deletion handling

8. **Flush Mechanism**
   - Moves data from memtable to SSTable
   - Creates immutable SSTable
   - Clears memtable after flush

9. **Read Path**
   - Merges data from memtable (latest writes) and all SSTables
   - Handles tombstone filtering
   - Uses latest timestamp wins for conflict resolution

10. **Replication**
    - Multiple nodes store copies of data
    - Configurable replication factor
    - Coordinator writes to all replicas

11. **Token Ring / Partitioner**
    - Maps partition keys to tokens using consistent hashing
    - Distributes data across nodes
    - Determines replica nodes for each partition

12. **Coordinator**
    - Handles client requests
    - Determines replica nodes using partitioner
    - Sends writes/reads to replicas
    - Merges results from multiple replicas

13. **Keyspace**
    - Container for tables (similar to database in SQL)
    - Each keyspace contains multiple tables
    - Provides logical separation of data

14. **Table with Schema**
    - Wraps ColumnFamilyStore with schema definition
    - Defines partition key, row key, and column names
    - Enables DDL/DML operations with SQL-like syntax
    - **Note**: Row key is a simplified clustering column (identifies rows within partition, but no ordering support)

15. **DDL Statements**
    - CREATE KEYSPACE - creates a new keyspace
    - CREATE TABLE - creates a table with schema definition

16. **DML Statements**
    - INSERT - inserts data with column values
    - SELECT - queries data with WHERE clause (partition key and row key)
    - DELETE - deletes columns using tombstones

17. **Column-Oriented Storage (Wide-Column Store)**
    - **Sparse Data**: Rows can have different sets of columns
    - **Dynamic Columns**: Columns can be added on-the-fly without schema changes
    - **Column-Level Operations**: Update/delete individual columns independently
    - **Cell-Level Timestamp Resolution**: Each cell resolved independently during merges
    - **Independent Cells**: Each cell has its own timestamp and can be updated separately

## ⚠️ Concepts Simplified / Missing

This educational implementation simplifies or omits several production Cassandra features:

1. **CommitLog** - No durability logging (writes are only in-memory until flush)
2. **Real Disk I/O** - SSTables are simulated in-memory, not written to disk
3. **Compaction** - No merging of SSTables over time
4. **Bloom Filters** - No probabilistic data structures for fast lookups
5. **Indexing** - No secondary indexes or clustering column support
6. **Range Queries** - No clustering column range scans
7. **Advanced Consistency Levels** - Uses simple "latest timestamp wins" instead of QUORUM/ONE/ALL
8. **GC Grace Seconds** - No automatic tombstone purging after grace period
9. **Multi-threaded Concurrency** - Single-threaded for educational clarity
10. **Network Layer** - Direct method calls instead of network communication
11. **Repair Mechanism** - No anti-entropy repair between replicas
12. **Hinted Handoff** - No handling of temporarily unavailable nodes

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                      Coordinator                             │
│  - Receives client requests                                 │
│  - Uses Partitioner to find replica nodes                   │
│  - Coordinates writes/reads across replicas                 │
│  - Merges results using latest timestamp wins               │
└─────────────────────────────────────────────────────────────┘
                            │
                            ▼
┌─────────────────────────────────────────────────────────────┐
│                    Partitioner / Token Ring                  │
│  - Maps partition keys to tokens (consistent hashing)      │
│  - Distributes data across nodes                            │
│  - Determines replica nodes for each partition              │
└─────────────────────────────────────────────────────────────┘
                            │
        ┌───────────────────┼───────────────────┐
        ▼                   ▼                   ▼
┌──────────────┐  ┌──────────────┐  ┌──────────────┐
│   Node 0     │  │   Node 1     │  │   Node 2     │
│              │  │              │  │              │
│ ┌──────────┐ │  │ ┌──────────┐ │  │ ┌──────────┐ │
│ │ Column   │ │  │ │ Column   │ │  │ │ Column   │ │
│ │ Family   │ │  │ │ Family   │ │  │ │ Family   │ │
│ │ Store    │ │  │ │ Store    │ │  │ │ Store    │ │
│ │          │ │  │ │          │ │  │ │          │ │
│ │ ┌──────┐ │ │  │ │ ┌──────┐ │ │  │ │ ┌──────┐ │ │
│ │ │Mem-  │ │ │  │ │ │Mem-  │ │ │  │ │ │Mem-  │ │ │
│ │ │table │ │ │  │ │ │table │ │ │  │ │ │table │ │ │
│ │ └──────┘ │ │  │ │ └──────┘ │ │  │ │ └──────┘ │ │
│ │          │ │  │ │          │ │  │ │          │ │
│ │ ┌──────┐ │ │  │ │ ┌──────┐ │ │  │ │ ┌──────┐ │ │
│ │ │SST-  │ │ │  │ │ │SST-  │ │ │  │ │ │SST-  │ │ │
│ │ │ables │ │ │  │ │ │ables │ │ │  │ │ │ables │ │ │
│ │ └──────┘ │ │  │ │ └──────┘ │ │  │ │ └──────┘ │ │
│ └──────────┘ │  │ └──────────┘ │  │ └──────────┘ │
└──────────────┘  └──────────────┘  └──────────────┘
```

## 📖 Write Path

1. Client sends write request to Coordinator
2. Coordinator uses Partitioner to determine replica nodes
3. Write is sent to all replica nodes
4. Each node writes to its Memtable
5. If Memtable size exceeds threshold, it's flushed to SSTable

```
Client → Coordinator → Partitioner → [Node1, Node2, ...] → Memtable → (Flush) → SSTable
```

## 📖 Read Path

1. Client sends read request to Coordinator
2. Coordinator uses Partitioner to find replica nodes
3. Read from all replicas (from Memtable + all SSTables)
4. Merge results using latest timestamp wins
5. Filter out tombstones
6. Return merged result to client

```
Client → Coordinator → Partitioner → [Node1, Node2, ...] → Merge(Memtable + SSTables) → Filter Tombstones → Client
```

## 🚀 Usage

### Building the Project

```bash
./gradlew build
```

### Running the Demo

```bash
./gradlew run
```

Or:

```bash
java -cp build/classes/java/main org.example.Main
```

### Important Note: Row Key vs Clustering Columns

**Our "row key" is similar to clustering columns in real Cassandra**, but simplified:

- ✅ **Similar**: Identifies rows within a partition (like clustering column)
- ❌ **Missing**: Ordering (rows stored in HashMap, not sorted)
- ❌ **Missing**: Range queries (can only query exact row key match)
- ❌ **Missing**: Multiple clustering columns (only single row key)

**Real Cassandra Example:**
```cql
CREATE TABLE events (
    user_id TEXT,           -- Partition key
    event_time TIMESTAMP,   -- Clustering column (for ordering)
    event_type TEXT,
    PRIMARY KEY (user_id, event_time)
);

-- Can query ranges:
SELECT * FROM events 
WHERE user_id = 'U001' 
  AND event_time >= '2024-01-01';  -- Range query on clustering column
```

**Our Simplified Model:**
```java
// Single row key, no ordering, no range queries
TableSchema schema = new TableSchema(
    "users",
    "user_id",      // Partition key
    "username",     // Row key (simplified clustering column)
    columns
);

// Only exact match:
Row row = coordinator.read("users", "U001", "alice_smith");  // Exact match only
```

See `CLUSTERING_COLUMNS_EXPLANATION.md` for detailed comparison.

### Example Code

#### Basic API (Low-level)

```java
// Create cluster
Partitioner partitioner = new Partitioner();
List<Node> nodes = new ArrayList<>();
for (int i = 0; i < 3; i++) {
    long token = (long) (i * (Long.MAX_VALUE / 3));
    Node node = new Node(i, token);
    nodes.add(node);
    partitioner.addNode(i, token);
}

Coordinator coordinator = new Coordinator(partitioner, nodes, 2, 1024 * 1024);

// Write data
coordinator.write("users", "user123", "row1", "name", "Alice", System.currentTimeMillis());

// Read data
Row row = coordinator.read("users", "user123", "row1");

// Delete data (tombstone)
coordinator.delete("users", "user123", "row1", "email", System.currentTimeMillis());

// Flush memtable to SSTable
coordinator.flushAll();
```

#### DDL/DML Statements (High-level, SQL-like)

```java
// Create cluster (same as above)
Coordinator coordinator = ...;
Map<String, Keyspace> keyspaces = new HashMap<>();

// DDL: CREATE KEYSPACE
DDLStatement.createKeyspace("ecommerce", keyspaces);

// DDL: CREATE TABLE
Set<String> columns = new HashSet<>(Arrays.asList(
    "user_id", "username", "name", "email", "age"
));
DDLStatement.createTable("ecommerce", "users", 
    "user_id",      // partition key
    "username",     // row key
    columns,
    keyspaces,
    1024 * 1024);

// DML: INSERT
DMLStatement dml = new DMLStatement(coordinator, keyspaces);
Map<String, String> userData = new HashMap<>();
userData.put("user_id", "U001");
userData.put("username", "alice");
userData.put("name", "Alice Smith");
userData.put("email", "alice@example.com");
userData.put("age", "28");
dml.insert("ecommerce", "users", userData);

// DML: SELECT
Map<String, String> whereClause = DMLStatement.createWhereClause(
    "user_id", "U001", 
    "username", "alice"
);
List<Map<String, String>> results = dml.select("ecommerce", "users", whereClause);
for (Map<String, String> row : results) {
    System.out.println("User: " + row);
}

// DML: DELETE
dml.delete("ecommerce", "users", "email", whereClause);
```

## 📦 Project Structure

```
mini-cassandra/
├── src/main/java/org/example/
│   ├── Main.java                          # Demo application
│   ├── model/
│   │   ├── Cell.java                      # Single cell (column value)
│   │   ├── Row.java                       # Row within partition
│   │   └── Partition.java                 # Partition (data unit)
│   ├── storage/
│   │   ├── Memtable.java                  # In-memory write buffer
│   │   └── SSTable.java                   # Immutable storage
│   ├── store/
│   │   └── ColumnFamilyStore.java         # Manages column family
│   ├── schema/
│   │   ├── Keyspace.java                  # Keyspace container
│   │   ├── Table.java                     # Table with schema
│   │   └── TableSchema.java               # Table schema definition
│   ├── statement/
│   │   ├── DDLStatement.java              # CREATE KEYSPACE, CREATE TABLE
│   │   └── DMLStatement.java              # INSERT, SELECT, DELETE
│   └── cluster/
│       ├── Partitioner.java               # Token ring / consistent hashing
│       ├── Node.java                      # Cassandra node
│       └── Coordinator.java               # Request coordinator
├── build.gradle                           # Build configuration
└── README.md                              # This file
```

## 🎓 Educational Value

This implementation is designed for learning and understanding:

- **LSM-Tree Structure**: Memtable + SSTables pattern
- **Distributed Systems**: Replication, token ring, consistent hashing
- **Data Models**: Partition-based, column-family storage
- **Consistency**: Latest timestamp wins, eventual consistency concepts
- **Storage Patterns**: Write-optimized (memtable) vs read-optimized (SSTable) tradeoffs
- **DDL/DML Operations**: SQL-like statements for schema and data manipulation
- **Schema Management**: Keyspace and table definitions with partition/row keys

## 🔍 Key Design Decisions

1. **In-Memory SSTables**: Real Cassandra writes SSTables to disk, but we simulate them in-memory for simplicity
2. **Single-Threaded**: No concurrency to keep the educational focus on core concepts
3. **Simplified Hashing**: Uses FNV-like hash instead of Murmur3 for clarity
4. **No Network Layer**: Direct method calls instead of network communication
5. **Latest Timestamp Wins**: Simplified consistency model

## 📝 Notes

- This is an **educational implementation**, not production-ready
- Real Cassandra has many more optimizations (compaction, bloom filters, etc.)
- Single-threaded for clarity; production Cassandra is highly concurrent
- SSTables are in-memory; real Cassandra persists to disk

## 🤝 Contributing

This is an educational project. Feel free to extend it with:
- Compaction implementation
- Bloom filters
- Secondary indexes
- Multi-threaded concurrency
- Network layer simulation
- Disk persistence for SSTables

## 📄 License

This is an educational project for learning purposes.

