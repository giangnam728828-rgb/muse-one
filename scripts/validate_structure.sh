#!/usr/bin/env bash
# MUSE ONE 仓库结构校验 —— CI 基础检查
# 校验：必备文件、模块规划目录、.gitignore 覆盖类别、基础密钥形态扫描
set -euo pipefail

fail=0

check_file() {
  if [[ -f "$1" ]]; then
    echo "OK   file  $1"
  else
    echo "MISS file  $1"
    fail=1
  fi
}

check_dir() {
  if [[ -d "$1" ]]; then
    echo "OK   dir   $1"
  else
    echo "MISS dir   $1"
    fail=1
  fi
}

echo "== 1. 必备文件 =="
check_file README.md
check_file .gitignore
check_file docs/AI_ROLES.md
check_file docs/AUDIT_TEMPLATE.md
check_file docs/TASK_TEMPLATE.md
check_file docs/ACCEPTANCE_CHECKLIST.md
check_file .github/workflows/ci.yml
check_file scripts/validate_structure.sh
check_file settings.gradle.kts
check_file build.gradle.kts
check_file gradle.properties

echo "== 2. 模块规划目录 =="
for m in app core-domain core-ui core-adapters core-player core-data core-auth; do
  check_dir "$m"
  check_file "$m/README.md"
  check_file "$m/build.gradle.kts"
done

echo "== 3. .gitignore 必须覆盖的类别 =="
for pat in '.gradle' 'build' '.idea' 'local.properties' '*.keystore' '*.jks' '.env' '*.apk' '.kotlin'; do
  # 忽略模式允许带尾部斜杠（.gradle/ 与 .gradle 等价），比较时去掉斜杠
  if grep -xF -- "$pat" .gitignore >/dev/null || sed 's:/$::' .gitignore | grep -qxF -- "$pat"; then
    echo "OK   ignore $pat"
  else
    echo "MISS ignore $pat"
    fail=1
  fi
done

echo "== 4. 基础密钥形态扫描 =="
# 提交内容不得包含真实凭据形态：云厂商 AK、GitHub PAT、私钥块
if grep -rE --exclude-dir=.git -e 'AKIA[0-9A-Z]{16}' -e 'ghp_[0-9A-Za-z]{36}' -e 'BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY' . >/dev/null 2>&1; then
  echo "FAIL secret pattern found"
  fail=1
else
  echo "OK   no secret patterns"
fi

if [[ $fail -ne 0 ]]; then
  echo "结构校验未通过"
  exit 1
fi
echo "结构校验通过"
