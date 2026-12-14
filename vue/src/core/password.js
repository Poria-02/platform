const passwordMinLength = 8
export const passwordMaxLength = 20

export const passwordRule = {
  pattern: new RegExp(String.raw`^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])\S{${passwordMinLength},${passwordMaxLength}}$`),
  message: `密码需包含大小写字母、数字和特殊符号，长度为 ${passwordMinLength}–${passwordMaxLength} 位`,
  trigger: 'blur'
}
