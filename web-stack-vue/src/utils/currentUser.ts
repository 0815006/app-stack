const EMP_NO_KEY = 'stack_current_emp_no'
const EMP_NO_REGEX = /^\d{7}$/

export function getCurrentEmpNo(): string {
  return localStorage.getItem(EMP_NO_KEY) || ''
}

export function setCurrentEmpNo(empNo: string): void {
  localStorage.setItem(EMP_NO_KEY, empNo)
}

export function isEmpNoValid(empNo: string): boolean {
  return EMP_NO_REGEX.test(empNo)
}

export function clearCurrentEmpNo(): void {
  localStorage.removeItem(EMP_NO_KEY)
}
