package org.example;

import org.example.cluster.Coordinator;
import org.example.cluster.Node;
import org.example.cluster.Partitioner;
import org.example.model.Cell;
import org.example.model.Partition;
import org.example.model.Row;
import org.example.schema.Keyspace;
import org.example.statement.DDLStatement;
import org.example.statement.DMLStatement;

import java.util.*;

/**
 * Main class demonstrating Mini-Cassandra implementation.
 * 
 * This educational implementation includes:
 * - ColumnFamily / ColumnFamilyStore
 * - Partition-based data model
 * - Memtable (in-memory writes)
 * - SSTable (immutable storage, simulated in-memory)
 * - Tombstones for deletions
 * - Flush mechanism (memtable -> SSTable)
 * - Read path (merge memtable + SSTables, handle tombstones)
 * - Replication across nodes
 * - Token Ring / Partitioner for data distribution
 * - Coordinator for client requests
 */
public class Main {
    public static void main(String[] args) {
        System.out.println("=== Mini-Cassandra Demo ===\n");

        // Initialize cluster
        int numNodes = 3;
        int replicationFactor = 2;
        long maxMemtableSizeBytes = 1024 * 1024; // 1 MB (large enough to avoid auto-flush)

        Partitioner partitioner = new Partitioner();
        List<Node> nodes = new ArrayList<>();

        // Create nodes and add to token ring
        System.out.println("Creating cluster with " + numNodes + " nodes...");
        for (int i = 0; i < numNodes; i++) {
            long token = (long) (i * (Long.MAX_VALUE / numNodes)); // Distribute tokens evenly
            Node node = new Node(i, token);
            nodes.add(node);
            partitioner.addNode(i, token);
            System.out.println("  Node " + i + " added with token " + token);
        }

        // Create coordinator
        Coordinator coordinator = new Coordinator(partitioner, nodes, replicationFactor, maxMemtableSizeBytes);
        System.out.println("Replication factor: " + replicationFactor + "\n");

        String columnFamily = "users";
        String partitionKey = "user123";
        String rowKey = "row1";
        long currentTime = System.currentTimeMillis();

        // Demo 1: Write data
        System.out.println("=== Demo 1: Writing Data ===");
        coordinator.write(columnFamily, partitionKey, rowKey, "name", "Alice", currentTime++);
        coordinator.write(columnFamily, partitionKey, rowKey, "email", "alice@example.com", currentTime++);
        coordinator.write(columnFamily, partitionKey, rowKey, "age", "30", currentTime++);

        // Read back
        System.out.println("\nReading data:");
        Row row = coordinator.read(columnFamily, partitionKey, rowKey);
        if (row != null) {
            Map<String, Cell> cells = row.getCells();
            for (Map.Entry<String, Cell> entry : cells.entrySet()) {
                System.out.println("  " + entry.getKey() + " = " + entry.getValue().getValue() + 
                        " (timestamp: " + entry.getValue().getTimestamp() + ")");
            }
        }
        System.out.println();

        // Demo 2: Update data (higher timestamp wins)
        System.out.println("=== Demo 2: Updating Data (Timestamp-based) ===");
        long updateTime = currentTime + 1000; // Later timestamp
        coordinator.write(columnFamily, partitionKey, rowKey, "age", "31", updateTime);

        System.out.println("\nReading after update:");
        row = coordinator.read(columnFamily, partitionKey, rowKey);
        if (row != null) {
            Cell ageCell = row.getCell("age");
            System.out.println("  age = " + ageCell.getValue() + " (timestamp: " + ageCell.getTimestamp() + ")");
        }
        System.out.println();

        // Demo 3: Delete data (tombstone)
        System.out.println("=== Demo 3: Deleting Data (Tombstone) ===");
        long deleteTime = System.currentTimeMillis();
        coordinator.delete(columnFamily, partitionKey, rowKey, "email", deleteTime);

        System.out.println("\nReading after delete:");
        row = coordinator.read(columnFamily, partitionKey, rowKey);
        if (row != null) {
            Map<String, Cell> cells = row.getCells();
            System.out.println("  Remaining columns:");
            for (Map.Entry<String, Cell> entry : cells.entrySet()) {
                System.out.println("    " + entry.getKey() + " = " + entry.getValue().getValue());
            }
            Cell emailCell = row.getCell("email");
            if (emailCell == null) {
                System.out.println("  email column deleted (tombstone applied)");
            }
        }
        System.out.println();

        // Demo 4: Flush memtable to SSTable
        System.out.println("=== Demo 4: Flushing Memtable to SSTable ===");
        System.out.println("Before flush:");
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            var cfs = node.getColumnFamilyStore(columnFamily);
            if (cfs != null) {
                System.out.println("  Node " + i + ": " + cfs);
            }
        }

        coordinator.flushAll();

        System.out.println("\nAfter flush:");
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            var cfs = node.getColumnFamilyStore(columnFamily);
            if (cfs != null) {
                System.out.println("  Node " + i + ": " + cfs);
                System.out.println("    SSTables: " + cfs.getSSTables().size());
            }
        }
        System.out.println();

        // Demo 5: Read path (merges memtable + SSTables)
        System.out.println("=== Demo 5: Read Path (Memtable + SSTables) ===");
        // Write new data (goes to memtable)
        coordinator.write(columnFamily, partitionKey, rowKey, "city", "New York", System.currentTimeMillis());
        
        System.out.println("\nReading after new write (should merge memtable + SSTable):");
        row = coordinator.read(columnFamily, partitionKey, rowKey);
        if (row != null) {
            Map<String, Cell> cells = row.getCells();
            System.out.println("  All columns (merged from memtable + SSTables):");
            for (Map.Entry<String, Cell> entry : cells.entrySet()) {
                System.out.println("    " + entry.getKey() + " = " + entry.getValue().getValue());
            }
        }
        System.out.println();

        // Demo 6: Multiple partitions
        System.out.println("=== Demo 6: Multiple Partitions ===");
        coordinator.write(columnFamily, "user456", "row1", "name", "Bob", System.currentTimeMillis());
        coordinator.write(columnFamily, "user456", "row1", "age", "25", System.currentTimeMillis());

        System.out.println("\nReading partition user456:");
        Partition partition = coordinator.readPartition(columnFamily, "user456");
        if (partition != null) {
            System.out.println("  Partition " + partition.getPartitionKey() + " has " + partition.getRows().size() + " row(s)");
            Row row2 = partition.readRow("row1");
            if (row2 != null) {
                Map<String, Cell> cells = row2.getCells();
                for (Map.Entry<String, Cell> entry : cells.entrySet()) {
                    System.out.println("    " + entry.getKey() + " = " + entry.getValue().getValue());
                }
            }
        }
        System.out.println();

        // Demo 7: Token ring and data distribution
        System.out.println("=== Demo 7: Token Ring and Replication ===");
        String[] partitionKeys = {"user123", "user456", "user789"};
        for (String pk : partitionKeys) {
            long token = partitioner.getToken(pk);
            int primaryNode = partitioner.getNodeForPartition(pk);
            List<Integer> replicas = partitioner.getReplicaNodes(pk, replicationFactor);
            System.out.println("  Partition " + pk + ":");
            System.out.println("    Token: " + token);
            System.out.println("    Primary node: " + primaryNode);
            System.out.println("    Replicas: " + replicas);
        }

        // Demo 7 is already done above, continuing...

        // ============================================================
        // NEW: DDL/DML Statements with Keyspaces and Tables
        // ============================================================
        System.out.println("\n\n" + "=".repeat(60));
        System.out.println("=== NEW: DDL/DML Statements Demo ===");
        System.out.println("=".repeat(60) + "\n");

        // Store keyspaces
        Map<String, Keyspace> keyspaces = new HashMap<>();

        // Demo 8: CREATE KEYSPACE
        System.out.println("=== Demo 8: CREATE KEYSPACE ===");
        DDLStatement.createKeyspace("ecommerce", keyspaces);
        DDLStatement.createKeyspace("social_media", keyspaces);
        System.out.println();

        // Demo 9: CREATE TABLE
        System.out.println("=== Demo 9: CREATE TABLE ===");
        
        // Create users table in ecommerce keyspace
        Set<String> userColumns = new HashSet<>(Arrays.asList(
                "user_id", "username", "name", "email", "age", "city"
        ));
        DDLStatement.createTable("ecommerce", "users", 
                "user_id",      // partition key
                "username",     // row key
                userColumns,
                keyspaces,
                maxMemtableSizeBytes);

        // Create products table
        Set<String> productColumns = new HashSet<>(Arrays.asList(
                "product_id", "category", "name", "price", "description", "stock"
        ));
        DDLStatement.createTable("ecommerce", "products",
                "product_id",   // partition key
                "category",     // row key
                productColumns,
                keyspaces,
                maxMemtableSizeBytes);
        System.out.println();

        // Demo 10: INSERT statements
        System.out.println("=== Demo 10: INSERT Statements ===");
        DMLStatement dml = new DMLStatement(coordinator, keyspaces);

        // Insert into users table
        Map<String, String> user1 = new HashMap<>();
        user1.put("user_id", "U001");
        user1.put("username", "alice_smith");
        user1.put("name", "Alice Smith");
        user1.put("email", "alice@example.com");
        user1.put("age", "28");
        user1.put("city", "New York");
        dml.insert("ecommerce", "users", user1);

        Map<String, String> user2 = new HashMap<>();
        user2.put("user_id", "U002");
        user2.put("username", "bob_jones");
        user2.put("name", "Bob Jones");
        user2.put("email", "bob@example.com");
        user2.put("age", "35");
        user2.put("city", "San Francisco");
        dml.insert("ecommerce", "users", user2);

        // Insert into products table
        Map<String, String> product1 = new HashMap<>();
        product1.put("product_id", "P001");
        product1.put("category", "Electronics");
        product1.put("name", "Laptop");
        product1.put("price", "999.99");
        product1.put("description", "High-performance laptop");
        product1.put("stock", "50");
        dml.insert("ecommerce", "products", product1);

        Map<String, String> product2 = new HashMap<>();
        product2.put("product_id", "P002");
        product2.put("category", "Electronics");
        product2.put("name", "Smartphone");
        product2.put("price", "699.99");
        product2.put("description", "Latest model smartphone");
        product2.put("stock", "100");
        dml.insert("ecommerce", "products", product2);
        System.out.println();

        // Demo 11: SELECT statements
        System.out.println("=== Demo 11: SELECT Statements ===");
        
        // SELECT specific row
        System.out.println("\nSELECT * FROM ecommerce.users WHERE user_id='U001' AND username='alice_smith':");
        Map<String, String> where1 = DMLStatement.createWhereClause("user_id", "U001", "username", "alice_smith");
        List<Map<String, String>> results1 = dml.select("ecommerce", "users", where1);
        for (Map<String, String> resultRow1 : results1) {
            System.out.println("  Result:");
            for (Map.Entry<String, String> entry : resultRow1.entrySet()) {
                System.out.println("    " + entry.getKey() + " = " + entry.getValue());
            }
        }

        // SELECT all rows in a partition
        System.out.println("\nSELECT * FROM ecommerce.products WHERE product_id='P001':");
        Map<String, String> where2 = DMLStatement.createWhereClause("product_id", "P001");
        List<Map<String, String>> results2 = dml.select("ecommerce", "products", where2);
        for (Map<String, String> resultRow2 : results2) {
            System.out.println("  Result:");
            for (Map.Entry<String, String> entry : resultRow2.entrySet()) {
                System.out.println("    " + entry.getKey() + " = " + entry.getValue());
            }
        }
        System.out.println();

        // Demo 12: DELETE statement
        System.out.println("=== Demo 12: DELETE Statement ===");
        Map<String, String> where3 = DMLStatement.createWhereClause("user_id", "U001", "username", "alice_smith");
        dml.delete("ecommerce", "users", "email", where3);

        // Verify deletion with SELECT
        System.out.println("\nVerifying deletion - SELECT after DELETE:");
        List<Map<String, String>> results3 = dml.select("ecommerce", "users", where1);
        for (Map<String, String> resultRow3 : results3) {
            System.out.println("  Result:");
            for (Map.Entry<String, String> entry : resultRow3.entrySet()) {
                System.out.println("    " + entry.getKey() + " = " + entry.getValue());
            }
            if (!resultRow3.containsKey("email") || resultRow3.get("email") == null) {
                System.out.println("  ✓ email column successfully deleted (tombstone applied)");
            }
        }
        System.out.println();

        // Demo 13: Flush with new schema
        System.out.println("=== Demo 13: Flush with Schema ===");
        coordinator.flushAll();

        // Show keyspace structure
        System.out.println("\nKeyspace structure:");
        for (Keyspace keyspace : keyspaces.values()) {
            System.out.println("  " + keyspace);
            for (var table : keyspace.getTables().values()) {
                System.out.println("    Table: " + table.getTableName());
                System.out.println("      Schema: " + table.getSchema());
                System.out.println("      CFS: " + table.getColumnFamilyStore());
            }
        }

        // Demo 14: Column-Oriented Features (Sparse Data, Dynamic Columns)
        System.out.println("\n=== Demo 14: Column-Oriented Features ===");
        
        // Demonstrate sparse data - different rows have different columns
        System.out.println("\n14.1 Sparse Data (Different rows have different columns):");
        Map<String, String> sparseRow1 = new HashMap<>();
        sparseRow1.put("user_id", "U003");
        sparseRow1.put("username", "charlie_brown");
        sparseRow1.put("name", "Charlie Brown");
        sparseRow1.put("email", "charlie@example.com");
        // Note: no age, no city - this is OK! Sparse data is supported.
        dml.insert("ecommerce", "users", sparseRow1);

        Map<String, String> sparseRow2 = new HashMap<>();
        sparseRow2.put("user_id", "U004");
        sparseRow2.put("username", "diana_prince");
        sparseRow2.put("name", "Diana Prince");
        sparseRow2.put("age", "25");
        sparseRow2.put("city", "Seattle");
        // Note: no email - different columns than U003!
        dml.insert("ecommerce", "users", sparseRow2);

        // Read sparse rows to see different column sets
        Map<String, String> whereU003 = DMLStatement.createWhereClause("user_id", "U003", "username", "charlie_brown");
        Map<String, String> whereU004 = DMLStatement.createWhereClause("user_id", "U004", "username", "diana_prince");
        
        List<Map<String, String>> resultU003 = dml.select("ecommerce", "users", whereU003);
        List<Map<String, String>> resultU004 = dml.select("ecommerce", "users", whereU004);
        
        System.out.println("  User U003 columns: " + resultU003.get(0).keySet());
        System.out.println("  User U004 columns: " + resultU004.get(0).keySet());
        System.out.println("  ✓ Different rows have different column sets (sparse data)!");

        // Demonstrate dynamic columns - add new column on-the-fly
        System.out.println("\n14.2 Dynamic Columns (Add new column without schema change):");
        Map<String, String> dynamicUpdate = new HashMap<>();
        dynamicUpdate.put("user_id", "U003");
        dynamicUpdate.put("username", "charlie_brown");
        dynamicUpdate.put("phone", "555-1234");  // New column! Not in original schema
        dynamicUpdate.put("preferences", "dark_mode");  // Another new column!
        dml.insert("ecommerce", "users", dynamicUpdate);
        
        List<Map<String, String>> resultAfterUpdate = dml.select("ecommerce", "users", whereU003);
        System.out.println("  User U003 columns after dynamic update: " + resultAfterUpdate.get(0).keySet());
        System.out.println("  ✓ New columns added without ALTER TABLE!");

        // Demonstrate column-level operations
        System.out.println("\n14.3 Column-Level Operations (Update/Delete individual columns):");
        
        // Update just the email column for U003 (others unchanged)
        Map<String, String> emailUpdate = new HashMap<>();
        emailUpdate.put("user_id", "U003");
        emailUpdate.put("username", "charlie_brown");
        emailUpdate.put("email", "charlie.newemail@example.com");  // Only email changes
        dml.insert("ecommerce", "users", emailUpdate);
        
        // Delete just the phone column (other columns unaffected)
        dml.delete("ecommerce", "users", "phone", whereU003);
        
        List<Map<String, String>> finalResult = dml.select("ecommerce", "users", whereU003);
        System.out.println("  Final columns for U003: " + finalResult.get(0).keySet());
        System.out.println("  Email updated: " + finalResult.get(0).get("email"));
        System.out.println("  Phone deleted: " + (finalResult.get(0).containsKey("phone") ? finalResult.get(0).get("phone") : "null (deleted)"));
        System.out.println("  ✓ Individual columns updated/deleted independently!");

        // Demonstrate cell-level timestamp resolution
        System.out.println("\n14.4 Cell-Level Timestamp Resolution (Each cell resolved independently):");
        
        // First insert U005 with some data
        Map<String, String> userU005 = new HashMap<>();
        userU005.put("user_id", "U005");
        userU005.put("username", "eve_adams");
        userU005.put("name", "Eve Adams");
        userU005.put("email", "eve@example.com");
        userU005.put("age", "29");
        dml.insert("ecommerce", "users", userU005);
        
        // Flush to SSTable (simulates older data)
        coordinator.flushAll();
        
        // Write newer values to memtable (should override SSTable values when merged)
        String columnFamilyName = "ecommerce.users";
        long baseTime = System.currentTimeMillis();
        coordinator.write(columnFamilyName, "U005", "eve_adams", 
                "email", "eve@new.com", baseTime + 1000);  // Newer timestamp
        coordinator.write(columnFamilyName, "U005", "eve_adams", 
                "age", "30", baseTime + 2000);  // Even newer timestamp
        coordinator.write(columnFamilyName, "U005", "eve_adams", 
                "city", "Boston", baseTime + 3000);  // New column added dynamically
        
        // Read merges memtable + SSTable, resolves each cell independently
        Map<String, String> whereU005 = DMLStatement.createWhereClause("user_id", "U005", "username", "eve_adams");
        List<Map<String, String>> mergedResult = dml.select("ecommerce", "users", whereU005);
        
        if (!mergedResult.isEmpty()) {
            Map<String, String> merged = mergedResult.get(0);
            System.out.println("  Merged result (memtable + SSTable, each cell resolved independently):");
            System.out.println("    name: " + merged.get("name") + " (from SSTable)");
            System.out.println("    email: " + merged.get("email") + " (memtable, newer timestamp)");
            System.out.println("    age: " + merged.get("age") + " (memtable, newest timestamp)");
            System.out.println("    city: " + merged.get("city") + " (memtable, new column)");
            System.out.println("  ✓ Each cell resolved independently based on its timestamp!");
            System.out.println("  ✓ New columns can be added on-the-fly!");
        }

        System.out.println("\n=== All Demos Complete ===");
        System.out.println("\nConcepts demonstrated:");
        System.out.println("  ✓ ColumnFamily / ColumnFamilyStore");
        System.out.println("  ✓ Partition-based data model");
        System.out.println("  ✓ Memtable (in-memory writes)");
        System.out.println("  ✓ SSTable (immutable storage)");
        System.out.println("  ✓ Tombstones for deletions");
        System.out.println("  ✓ Flush mechanism");
        System.out.println("  ✓ Read path (merge memtable + SSTables)");
        System.out.println("  ✓ Replication across nodes");
        System.out.println("  ✓ Token Ring / Partitioner");
        System.out.println("  ✓ Coordinator pattern");
        System.out.println("  ✓ Keyspace (database-like container)");
        System.out.println("  ✓ Table with schema definition");
        System.out.println("  ✓ DDL statements (CREATE KEYSPACE, CREATE TABLE)");
        System.out.println("  ✓ DML statements (INSERT, SELECT, DELETE)");
        System.out.println("  ✓ Column-Oriented Storage (Wide-Column Store)");
        System.out.println("    - Sparse data (rows can have different columns)");
        System.out.println("    - Dynamic columns (add on-the-fly)");
        System.out.println("    - Column-level operations (update/delete individual columns)");
        System.out.println("    - Cell-level timestamp resolution");
    }
}
