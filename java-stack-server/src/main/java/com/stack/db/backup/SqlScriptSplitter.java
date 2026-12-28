package com.stack.db.backup;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 流式 SQL 脚本拆分：按分号切分语句，正确处理单引号、双引号与注释。
 */
public final class SqlScriptSplitter {

    private SqlScriptSplitter() {
    }

    public interface StatementHandler {
        void handle(String statement) throws Exception;
    }

    public static void read(Reader reader, StatementHandler handler) throws IOException {
        BufferedReader bufferedReader = new BufferedReader(reader);
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        int ch;
        while ((ch = bufferedReader.read()) != -1) {
            char c = (char) ch;
            char next = (char) 0;
            if (c == '\n') {
                inLineComment = false;
            }
            if (inLineComment) {
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && bufferedReader.markSupported()) {
                    bufferedReader.mark(1);
                    int peek = bufferedReader.read();
                    if (peek == '/') {
                        inBlockComment = false;
                    } else if (peek != -1) {
                        bufferedReader.reset();
                    }
                }
                continue;
            }
            if (!inSingle && !inDouble && c == '-' && bufferedReader.markSupported()) {
                bufferedReader.mark(2);
                int peek = bufferedReader.read();
                if (peek == '-') {
                    inLineComment = true;
                    continue;
                }
                if (peek != -1) {
                    bufferedReader.reset();
                }
            }
            if (!inSingle && !inDouble && c == '/' && bufferedReader.markSupported()) {
                bufferedReader.mark(2);
                int peek = bufferedReader.read();
                if (peek == '*') {
                    inBlockComment = true;
                    continue;
                }
                if (peek != -1) {
                    bufferedReader.reset();
                }
            }
            if (c == '\'' && !inDouble) {
                if (inSingle && bufferedReader.markSupported()) {
                    bufferedReader.mark(1);
                    int peek = bufferedReader.read();
                    if (peek == '\'') {
                        current.append(c).append((char) peek);
                        continue;
                    }
                    if (peek != -1) {
                        bufferedReader.reset();
                    }
                }
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            }
            if (c == ';' && !inSingle && !inDouble) {
                String statement = current.toString().trim();
                current.setLength(0);
                if (!statement.isEmpty()) {
                    try {
                        handler.handle(statement);
                    } catch (RuntimeException exception) {
                        throw exception;
                    } catch (Exception exception) {
                        throw new IllegalStateException(exception.getMessage(), exception);
                    }
                }
            } else {
                current.append(c);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            try {
                handler.handle(tail);
            } catch (RuntimeException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new IllegalStateException(exception.getMessage(), exception);
            }
        }
    }

    /**
     * 校验语句是否为危险语句：DROP / TRUNCATE / 无 WHERE 的 DELETE / 无 WHERE 的 UPDATE。
     */
    public static String dangerousReason(String statement) {
        String normalized = statement.replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)--.*$", " ")
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.startsWith("DROP ")) {
            return "脚本包含 DROP 语句";
        }
        if (normalized.startsWith("TRUNCATE ")) {
            return "脚本包含 TRUNCATE 语句";
        }
        if (normalized.startsWith("DELETE ") && !normalized.contains(" WHERE ")) {
            return "脚本包含无 WHERE 条件的 DELETE 语句";
        }
        if (normalized.startsWith("UPDATE ") && !normalized.contains(" WHERE ")) {
            return "脚本包含无 WHERE 条件的 UPDATE 语句";
        }
        return null;
    }

    public static List<String> splitAll(Reader reader) throws IOException {
        List<String> statements = new ArrayList<>();
        read(reader, statements::add);
        return statements;
    }
}
