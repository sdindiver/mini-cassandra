package org.example.statement;

import org.example.cluster.Coordinator;
import org.example.model.Cell;
import org.example.model.Partition;
import org.example.model.Row;
import org.example.schema.Keyspace;
import org.example.schema.Table;
import org.example.schema.TableSchema;

import java.util.*;

/**
 * DMLStatement - handles Data Manipulation Language statements.
 * Supports: INSERT, SELECT, DELETE
 */
public class DMLStatement {
    private final Coordinator coordinator;
    private final Map<String, Keyspace> keyspaces;

    public DMLStatement(Coordinator coordinator, Map<String, Keyspace> keyspaces) {
        this.coordinator = coordinator;
        this.keyspaces = keyspaces;
    }

    /**
     * Inserts data into a table.
     * Syntax: INSERT INTO <keyspace>.<table> (col1, col2, ...) VALUES (val1, val2, ...)
     * 
     * @param keyspaceName The keyspace name
     * @param tableName The table name
     * @param columnValues Map of column name to value
     * @return true if successful
     */
    public boolean insert(String keyspaceName, String tableName, Map<String, String> columnValues) {
        // Get table
        Keyspace keyspace = keyspaces.get(keyspaceName);
        if (keyspace == null) {
            throw new IllegalArgumentException("Keyspace does not exist: " + keyspaceName);
        }
        Table table = keyspace.getTable(tableName);
        if (table == null) {
            throw new IllegalArgumentException("Table does not exist: " + keyspaceName + "." + tableName);
        }

        TableSchema schema = table.getSchema();
        
        // Extract partition key and row key
        String partitionKey = columnValues.get(schema.getPartitionKeyColumn());
        String rowKey = columnValues.get(schema.getRowKeyColumn());
        
        if (partitionKey == null) {
            throw new IllegalArgumentException("Partition key column missing: " + schema.getPartitionKeyColumn());
        }
        if (rowKey == null) {
            throw new IllegalArgumentException("Row key column missing: " + schema.getRowKeyColumn());
        }

        // Get column family name (keyspace.table)
        String columnFamilyName = table.getFullName();
        long timestamp = System.currentTimeMillis();

        // Insert each column value
        boolean success = true;
        for (Map.Entry<String, String> entry : columnValues.entrySet()) {
            String columnName = entry.getKey();
            String value = entry.getValue();
            
            // Skip partition key and row key (they're used for routing, not stored as cells)
            if (columnName.equals(schema.getPartitionKeyColumn()) || 
                columnName.equals(schema.getRowKeyColumn())) {
                continue;
            }

            // Validate column exists in schema
            if (!schema.hasColumn(columnName)) {
                System.out.println("Warning: Column '" + columnName + "' not in schema, inserting anyway (dynamic columns)");
            }

            boolean writeSuccess = coordinator.write(columnFamilyName, partitionKey, rowKey, columnName, value, timestamp++);
            if (!writeSuccess) {
                success = false;
            }
        }

        System.out.println("✓ Inserted into " + keyspaceName + "." + tableName + 
                " (partition=" + partitionKey + ", row=" + rowKey + ")");
        return success;
    }

    /**
     * Selects data from a table.
     * Syntax: SELECT * FROM <keyspace>.<table> WHERE partition_key=? AND row_key=?
     * 
     * Simplified version - only supports partition key and row key in WHERE clause.
     * 
     * @param keyspaceName The keyspace name
     * @param tableName The table name
     * @param whereClause Map of column name to value for WHERE clause
     * @return List of rows (usually one row when specifying both partition and row key)
     */
    public List<Map<String, String>> select(String keyspaceName, String tableName, Map<String, String> whereClause) {
        // Get table
        Keyspace keyspace = keyspaces.get(keyspaceName);
        if (keyspace == null) {
            throw new IllegalArgumentException("Keyspace does not exist: " + keyspaceName);
        }
        Table table = keyspace.getTable(tableName);
        if (table == null) {
            throw new IllegalArgumentException("Table does not exist: " + keyspaceName + "." + tableName);
        }

        TableSchema schema = table.getSchema();
        String columnFamilyName = table.getFullName();

        // Extract partition key and row key from WHERE clause
        String partitionKey = whereClause.get(schema.getPartitionKeyColumn());
        String rowKey = whereClause.get(schema.getRowKeyColumn());

        List<Map<String, String>> results = new ArrayList<>();

        if (partitionKey != null && rowKey != null) {
            // Query specific row
            Row row = coordinator.read(columnFamilyName, partitionKey, rowKey);
            if (row != null) {
                Map<String, String> resultRow = new HashMap<>();
                resultRow.put(schema.getPartitionKeyColumn(), partitionKey);
                resultRow.put(schema.getRowKeyColumn(), rowKey);
                
                // Add all cell values
                Map<String, Cell> cells = row.getCells();
                for (Map.Entry<String, Cell> entry : cells.entrySet()) {
                    resultRow.put(entry.getKey(), entry.getValue().getValue());
                }
                results.add(resultRow);
            }
        } else if (partitionKey != null) {
            // Query entire partition (all rows)
            Partition partition = coordinator.readPartition(columnFamilyName, partitionKey);
            if (partition != null) {
                for (Map.Entry<String, Row> entry : partition.getRows().entrySet()) {
                    Row row = entry.getValue();
                    Map<String, String> resultRow = new HashMap<>();
                    resultRow.put(schema.getPartitionKeyColumn(), partitionKey);
                    resultRow.put(schema.getRowKeyColumn(), entry.getKey());
                    
                    Map<String, Cell> cells = row.getCells();
                    for (Map.Entry<String, Cell> cellEntry : cells.entrySet()) {
                        resultRow.put(cellEntry.getKey(), cellEntry.getValue().getValue());
                    }
                    results.add(resultRow);
                }
            }
        } else {
            throw new IllegalArgumentException("WHERE clause must include partition key: " + schema.getPartitionKeyColumn());
        }

        System.out.println("✓ Selected " + results.size() + " row(s) from " + keyspaceName + "." + tableName);
        return results;
    }

    /**
     * Deletes a column from a table.
     * Syntax: DELETE <column> FROM <keyspace>.<table> WHERE partition_key=? AND row_key=?
     * 
     * @param keyspaceName The keyspace name
     * @param tableName The table name
     * @param columnName Column to delete
     * @param whereClause Map with partition_key and row_key
     * @return true if successful
     */
    public boolean delete(String keyspaceName, String tableName, String columnName, Map<String, String> whereClause) {
        // Get table
        Keyspace keyspace = keyspaces.get(keyspaceName);
        if (keyspace == null) {
            throw new IllegalArgumentException("Keyspace does not exist: " + keyspaceName);
        }
        Table table = keyspace.getTable(tableName);
        if (table == null) {
            throw new IllegalArgumentException("Table does not exist: " + keyspaceName + "." + tableName);
        }

        TableSchema schema = table.getSchema();
        String columnFamilyName = table.getFullName();

        String partitionKey = whereClause.get(schema.getPartitionKeyColumn());
        String rowKey = whereClause.get(schema.getRowKeyColumn());

        if (partitionKey == null) {
            throw new IllegalArgumentException("WHERE clause must include partition key: " + schema.getPartitionKeyColumn());
        }
        if (rowKey == null) {
            throw new IllegalArgumentException("WHERE clause must include row key: " + schema.getRowKeyColumn());
        }

        long timestamp = System.currentTimeMillis();
        boolean success = coordinator.delete(columnFamilyName, partitionKey, rowKey, columnName, timestamp);

        System.out.println("✓ Deleted column '" + columnName + "' from " + keyspaceName + "." + tableName);
        return success;
    }

    /**
     * Helper method to create WHERE clause from key-value pairs.
     */
    public static Map<String, String> createWhereClause(String... keyValuePairs) {
        if (keyValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("WHERE clause must have even number of arguments (key-value pairs)");
        }
        Map<String, String> whereClause = new HashMap<>();
        for (int i = 0; i < keyValuePairs.length; i += 2) {
            whereClause.put(keyValuePairs[i], keyValuePairs[i + 1]);
        }
        return whereClause;
    }
}

