package org.example.statement;

import org.example.schema.Keyspace;
import org.example.schema.Table;
import org.example.schema.TableSchema;
import org.example.store.ColumnFamilyStore;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * DDLStatement - handles Data Definition Language statements.
 * Supports: CREATE KEYSPACE, CREATE TABLE
 */
public class DDLStatement {
    
    /**
     * Creates a keyspace.
     * Syntax: CREATE KEYSPACE <keyspace_name>
     */
    public static Keyspace createKeyspace(String keyspaceName, Map<String, Keyspace> keyspaces) {
        if (keyspaces.containsKey(keyspaceName)) {
            throw new IllegalArgumentException("Keyspace already exists: " + keyspaceName);
        }
        Keyspace keyspace = new Keyspace(keyspaceName);
        keyspaces.put(keyspaceName, keyspace);
        System.out.println("✓ Created keyspace: " + keyspaceName);
        return keyspace;
    }

    /**
     * Creates a table in a keyspace.
     * Syntax: CREATE TABLE <keyspace>.<table> (partition_key, row_key, column1, column2, ...)
     * 
     * @param keyspaceName The keyspace name
     * @param tableName The table name
     * @param partitionKeyColumn Column name for partition key
     * @param rowKeyColumn Column name for row key
     * @param columnNames Set of all column names (including partition and row keys)
     * @param keyspaces Map of all keyspaces
     * @param maxMemtableSizeBytes Max memtable size for ColumnFamilyStore
     * @return The created Table
     */
    public static Table createTable(String keyspaceName, String tableName, 
                                   String partitionKeyColumn, String rowKeyColumn,
                                   Set<String> columnNames,
                                   Map<String, Keyspace> keyspaces,
                                   long maxMemtableSizeBytes) {
        Keyspace keyspace = keyspaces.get(keyspaceName);
        if (keyspace == null) {
            throw new IllegalArgumentException("Keyspace does not exist: " + keyspaceName);
        }
        if (keyspace.hasTable(tableName)) {
            throw new IllegalArgumentException("Table already exists: " + keyspaceName + "." + tableName);
        }

        // Validate that partition key and row key are in column names
        if (!columnNames.contains(partitionKeyColumn)) {
            throw new IllegalArgumentException("Partition key column not found: " + partitionKeyColumn);
        }
        if (!columnNames.contains(rowKeyColumn)) {
            throw new IllegalArgumentException("Row key column not found: " + rowKeyColumn);
        }

        // Create schema
        TableSchema schema = new TableSchema(tableName, partitionKeyColumn, rowKeyColumn, columnNames);
        
        // Create ColumnFamilyStore (uses keyspace.table as the column family name)
        String columnFamilyName = keyspaceName + "." + tableName;
        ColumnFamilyStore cfs = new ColumnFamilyStore(columnFamilyName, maxMemtableSizeBytes);
        
        // Create Table
        Table table = new Table(keyspaceName, schema, cfs);
        keyspace.addTable(table);
        
        System.out.println("✓ Created table: " + keyspaceName + "." + tableName);
        System.out.println("  Schema: " + schema);
        return table;
    }

    /**
     * Helper method to parse column names from a comma-separated string.
     */
    public static Set<String> parseColumns(String columnList) {
        Set<String> columns = new HashSet<>();
        String[] parts = columnList.split(",");
        for (String part : parts) {
            String column = part.trim();
            if (!column.isEmpty()) {
                columns.add(column);
            }
        }
        return columns;
    }
}

