export function validateNewPassword(password: string, empNo: string, name: string): string | null {
  if (password.length < 8 || password.length > 64) {
    return '密码长度必须为 8 到 64 位'
  }
  if (!/^[\x21-\x7e]+$/.test(password)) {
    return '密码只能包含可打印 ASCII 字符且不能包含空格'
  }
  if (!/[a-z]/.test(password) || !/[A-Z]/.test(password)
    || !/\d/.test(password) || !/[^a-zA-Z0-9]/.test(password)) {
    return '密码必须同时包含大写字母、小写字母、数字和特殊字符'
  }
  const normalized = password.toLowerCase()
  if ((empNo && normalized.includes(empNo.toLowerCase()))
    || (name.trim() && normalized.includes(name.trim().toLowerCase()))) {
    return '密码不能包含员工号或姓名'
  }
  return null
}
