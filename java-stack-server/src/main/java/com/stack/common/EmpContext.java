package com.stack.common;

/**
 * 保存当前请求对应的操作员工号，请求结束后必须清理。
 */
public final class EmpContext {

    public static final String DEFAULT_EMP_NO = "0000000";
    private static final ThreadLocal<String> EMP_NO_HOLDER = new ThreadLocal<>();

    private EmpContext() {
    }

    public static void setEmpNo(String empNo) {
        EMP_NO_HOLDER.set(empNo);
    }

    public static String getEmpNo() {
        String empNo = EMP_NO_HOLDER.get();
        return empNo == null ? DEFAULT_EMP_NO : empNo;
    }

    public static void clear() {
        EMP_NO_HOLDER.remove();
    }
}
