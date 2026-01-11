package org.example.schema;

import java.util.*;

/**
 * TableSchema - defines the structure of a table.
 * Contains column definitions and partition/row key information.
 * 
 * Note: In real Cassandra, you can have multiple clustering columns for ordering.
 * Our simplified implementation uses a single "row key" which is similar to 
 * a single clustering column, but without ordering support.
 * 
 * Real Cassandra: PRIMARY KEY (partition_key, clustering_col1, clustering_col2, ...)
 * Our model:      PRIMARY KEY (partition_key, row_key)
 * 
 * The row key acts as a simplified clustering column - it identifies rows within
 * a partition, but doesn't provide ordering (we use HashMap, not sorted structure).
 */
public class TableSchema {
    private final String tableName;
    private final String partitionKeyColumn; // Partition key column name (determines data distribution)
    private final String rowKeyColumn; // Row key - simplified clustering column (identifies row within partition, but NO ordering in current implementation)
    private final Set<String> columnNames; // All column names

    public TableSchema(String tableName, String partitionKeyColumn, String rowKeyColumn, Set<String> columnNames) {
        this.tableName = tableName;
        this.partitionKeyColumn = partitionKeyColumn;
        this.rowKeyColumn = rowKeyColumn;
        this.columnNames = new HashSet<>(columnNames);
    }

    public String getTableName() {
        return tableName;
    }

    public String getPartitionKeyColumn() {
        return partitionKeyColumn;
    }

    public String getRowKeyColumn() {
        return rowKeyColumn;
    }

    public Set<String> getColumnNames() {
        return new HashSet<>(columnNames);
    }

    public boolean hasColumn(String columnName) {
        return columnNames.contains(columnName);
    }

    @Override
    public String toString() {
        return String.format("TableSchema{table='%s', partitionKey='%s', rowKey='%s', columns=%s}", 
                tableName, partitionKeyColumn, rowKeyColumn, columnNames);
    }
}

