package com.stack.db.dialect;

import java.util.List;

public record IndexInfo(String name, boolean unique, List<String> columns) {
}
