package org.example.schema;

import java.util.HashMap;
import java.util.Map;

/**
 * Keyspace - container for tables (similar to database in SQL).
 * Each keyspace contains multiple tables.
 */
public class Keyspace {
    private final String keyspaceName;
    private final Map<String, Table> tables; // Map from table name to Table

    public Keyspace(String keyspaceName) {
        this.keyspaceName = keyspaceName;
        this.tables = new HashMap<>();
    }

    /**
     * Adds a table to this keyspace.
     */
    public void addTable(Table table) {
        if (!table.getKeyspaceName().equals(keyspaceName)) {
            throw new IllegalArgumentException("Table keyspace doesn't match: " + table.getKeyspaceName());
        }
        tables.put(table.getTableName(), table);
    }

    /**
     * Gets a table by name.
     * Returns null if table doesn't exist.
     */
    public Table getTable(String tableName) {
        return tables.get(tableName);
    }

    /**
     * Checks if a table exists.
     */
    public boolean hasTable(String tableName) {
        return tables.containsKey(tableName);
    }

    public String getKeyspaceName() {
        return keyspaceName;
    }

    public Map<String, Table> getTables() {
        return new HashMap<>(tables);
    }

    @Override
    public String toString() {
        return String.format("Keyspace{name='%s', tables=%d}", keyspaceName, tables.size());
    }
}

