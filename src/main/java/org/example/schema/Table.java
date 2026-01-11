package org.example.schema;

import org.example.store.ColumnFamilyStore;

/**
 * Table - represents a Cassandra table with schema.
 * Wraps a ColumnFamilyStore with schema information.
 */
public class Table {
    private final String keyspaceName;
    private final TableSchema schema;
    private final ColumnFamilyStore columnFamilyStore;

    public Table(String keyspaceName, TableSchema schema, ColumnFamilyStore columnFamilyStore) {
        this.keyspaceName = keyspaceName;
        this.schema = schema;
        this.columnFamilyStore = columnFamilyStore;
    }

    public String getKeyspaceName() {
        return keyspaceName;
    }

    public String getTableName() {
        return schema.getTableName();
    }

    public String getFullName() {
        return keyspaceName + "." + schema.getTableName();
    }

    public TableSchema getSchema() {
        return schema;
    }

    public ColumnFamilyStore getColumnFamilyStore() {
        return columnFamilyStore;
    }

    @Override
    public String toString() {
        return String.format("Table{keyspace='%s', table='%s', schema=%s}", 
                keyspaceName, schema.getTableName(), schema);
    }
}

