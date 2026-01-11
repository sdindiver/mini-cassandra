# Column-Oriented / Wide-Column Store in Mini-Cassandra

## Is it Column-Oriented?

**Yes!** This implementation follows Cassandra's **wide-column store** (column-family) model, which is a type of column-oriented database. However, it's important to understand the distinction:

### Types of Column-Oriented Models:

1. **Pure Column-Oriented** (e.g., Parquet, columnar databases)
   - Columns stored separately in disk files
   - Optimized for analytical queries scanning entire columns
   - Good for OLAP workloads

2. **Wide-Column Store** (e.g., Cassandra, HBase) ← **Our Implementation**
   - Each cell stored independently with its own timestamp
   - Sparse data model (not all rows need all columns)
   - Optimized for column-level operations (read/update/delete individual columns)
   - Good for OLTP workloads with dynamic schemas

## How Our Implementation is Column-Oriented

### 1. **Independent Cells with Timestamps**

Each cell is an independent entity that can be:
- Written separately
- Updated independently
- Deleted individually (via tombstones)
- Has its own timestamp

```java
// Each cell is independent
Cell cell1 = new Cell("name", "Alice", timestamp1);
Cell cell2 = new Cell("email", "alice@example.com", timestamp2);
Cell cell3 = new Cell("age", "30", timestamp3);

// You can update just one column without affecting others
coordinator.write("users", "U001", "row1", "age", "31", newTimestamp);
// Only age column changes, name and email remain unchanged
```

### 2. **Sparse Data Model**

Rows don't need to have all columns. Different rows can have completely different sets of columns:

```java
// Row 1: Has name, email, age
Row row1 = ...; 
row1.addCell(new Cell("name", "Alice", t1));
row1.addCell(new Cell("email", "alice@example.com", t2));
row1.addCell(new Cell("age", "30", t3));

// Row 2: Has only name and city (no email, no age)
Row row2 = ...;
row2.addCell(new Cell("name", "Bob", t1));
row2.addCell(new Cell("city", "NYC", t2));

// This is perfectly valid! Sparse data is a key feature.
```

### 3. **Column-Level Operations**

You can operate on individual columns without touching the entire row:

```java
// Update just the email column
coordinator.write("users", "U001", "row1", "email", "newemail@example.com", timestamp);

// Delete just the age column (creates tombstone)
coordinator.delete("users", "U001", "row1", "age", timestamp);

// Read just specific columns
Row row = coordinator.read("users", "U001", "row1");
Cell emailCell = row.getCell("email");  // Only reads the email column
Cell ageCell = row.getCell("age");      // May return null (deleted/sparse)
```

### 4. **Dynamic Schema (No Fixed Schema)**

Columns can be added on-the-fly without schema changes:

```java
// Row initially has name, email
coordinator.write("users", "U001", "row1", "name", "Alice", t1);
coordinator.write("users", "U001", "row1", "email", "alice@example.com", t2);

// Later, add a new column without schema change
coordinator.write("users", "U001", "row1", "phone", "123-456-7890", t3);  // ✅ Works!

// Different row can have different columns
coordinator.write("users", "U002", "row1", "name", "Bob", t1);
coordinator.write("users", "U002", "row1", "city", "NYC", t2);  // No phone, no email
```

### 5. **Cell-Level Timestamp Resolution**

When merging data from memtable + SSTables, each cell is resolved independently based on its timestamp:

```java
// Memtable has: name="Alice_v1" (timestamp=100)
// SSTable1 has: name="Alice_v2" (timestamp=200) 
// SSTable2 has: email="alice@old.com" (timestamp=50)

// After merge:
// - name="Alice_v2" (latest timestamp wins: 200)
// - email="alice@old.com" (only exists in SSTable2)

// Each cell resolved independently! This is column-oriented merging.
```

## Storage Structure

### Current Structure (Wide-Column):
```
Keyspace
  └── Table (Column Family)
      └── Partition
          └── Row
              └── Map<ColumnName, Cell>  ← Cells stored by column name
                  ├── Cell("name", "Alice", timestamp1)
                  ├── Cell("email", "alice@example.com", timestamp2)
                  └── Cell("age", "30", timestamp3)
```

### Key Characteristics:

1. **Partition-level grouping**: Rows grouped by partition key (for distribution)
2. **Row-level grouping**: Cells grouped by row key (for logical grouping)
3. **Column-level access**: Cells accessed by column name (column-oriented access)
4. **Independent cells**: Each cell is independent with its own timestamp

## Comparison with Row-Oriented Databases

### Row-Oriented (e.g., MySQL):
```sql
-- Fixed schema: all rows must have all columns
CREATE TABLE users (
    id INT PRIMARY KEY,
    name VARCHAR(100),
    email VARCHAR(100),
    age INT
);

-- Must specify all columns (NULL if not provided)
INSERT INTO users VALUES (1, 'Alice', 'alice@example.com', 30);

-- Reading one column requires reading entire row
SELECT email FROM users WHERE id = 1;  -- Still reads name, age too
```

### Our Wide-Column Model:
```java
// No fixed schema - columns are dynamic
// Can add columns on-the-fly
coordinator.write("users", "U001", "row1", "name", "Alice", t1);
coordinator.write("users", "U001", "row1", "email", "alice@example.com", t2);
// Later: add new column without schema change
coordinator.write("users", "U001", "row1", "phone", "123-456", t3);

// Reading one column: can access just that cell
Row row = coordinator.read("users", "U001", "row1");
Cell email = row.getCell("email");  // Only accesses email column
// Other columns not touched if not needed

// Sparse data: row can have different columns
coordinator.write("users", "U002", "row1", "name", "Bob", t1);
// Bob has no email, age, phone - that's OK!
```

## Benefits of Column-Oriented Approach

1. **Sparse Data Efficiency**: 
   - Don't store NULLs for missing columns
   - Only store columns that have values
   - Reduces storage overhead

2. **Schema Flexibility**:
   - Add new columns without ALTER TABLE
   - Different rows can have different columns
   - Supports evolving data models

3. **Column-Level Operations**:
   - Update one column without locking entire row
   - Delete individual columns (tombstones)
   - Read only needed columns

4. **Timestamp-Based Resolution**:
   - Each cell resolved independently
   - Conflicts resolved per-cell, not per-row
   - Better for eventual consistency

5. **Time-Series Friendly**:
   - Can add time-series columns dynamically
   - Each timestamp can be a separate column
   - Natural fit for sensor data, events, etc.

## Limitations / Simplified Aspects

In our educational implementation, we simplify some aspects:

1. **In-Memory Storage**: Cells grouped in rows (Map<String, Cell>)
   - Real Cassandra stores cells more independently on disk
   - SSTables organize cells by row for efficient reads

2. **No Column-Level Indexing**: 
   - Real column-oriented systems often index columns separately
   - Our implementation reads entire row, then filters by column

3. **No Column Compression**:
   - Real column stores compress similar column values
   - Our cells stored as-is in memory

## Conclusion

**Yes, this is column-oriented** (wide-column style) because:
- ✅ Cells are independent entities
- ✅ Sparse data supported
- ✅ Column-level operations
- ✅ Dynamic schema
- ✅ Cell-level timestamp resolution

It follows Cassandra's **wide-column store** model, which is optimized for:
- Flexible schemas
- Sparse data
- Column-level operations
- Eventual consistency
- OLTP workloads

This is different from pure columnar databases (like Parquet) which are optimized for analytical column scans, but both are forms of column-oriented storage!

