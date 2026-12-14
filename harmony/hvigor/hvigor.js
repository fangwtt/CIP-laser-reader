/**
 * hvigor 启动器（命令行 / CI 使用；DevEco Studio 构建不经过本文件）。
 *
 * 查找顺序：
 *   1. 项目 node_modules/@ohos/hvigor（本地执行 `ohpm install --all` 或 CI 预装后生成）；
 *   2. DevEco Studio / 华为 command-line-tools 自带 hvigor（常见路径列表）；
 *   3. ~/.hvigor 缓存目录；
 *   4. 通过环境变量 HVIGOR_HOME 显式指定（如 HVIGOR_HOME=/opt/command-line-tools/hvigor）。
 *
 * 找到后以子进程方式运行 hvigor 入口（hvigor 会自行读取 hvigor-config.json5，
 * 并按 modelVersion 解析 @ohos/hvigor-ohos-plugin 等构建插件）。
 */
'use strict';
const path = require('path');
const fs = require('fs');
const os = require('os');
const { spawnSync } = require('child_process');

const projectDir = path.resolve(__dirname, '..');
const args = process.argv.slice(2);

function exists(p) {
  return typeof p === 'string' && p.length > 0 && fs.existsSync(p);
}

function findHvigorEntry() {
  const candidates = [];

  // 1. 显式环境变量
  if (process.env.HVIGOR_HOME) {
    candidates.push(
      path.join(process.env.HVIGOR_HOME, 'bin', 'hvigor.js'),
      path.join(process.env.HVIGOR_HOME, 'hvigor.js')
    );
  }

  // 2. 项目 node_modules（ohpm/npm 安装的 @ohos/hvigor）
  candidates.push(
    path.join(projectDir, 'node_modules', '@ohos', 'hvigor', 'bin', 'hvigor.js'),
    path.join(projectDir, 'node_modules', '@ohos', 'hvigor', 'hvigor.js'),
    path.join(projectDir, 'node_modules', '@ohos', 'hvigor', 'src', 'index.js')
  );

  // 3. DevEco Studio（macOS / Windows）
  if (process.platform === 'darwin') {
    candidates.push(
      '/Applications/DevEco-Studio.app/Contents/tools/hvigor/bin/hvigor.js',
      '/Applications/DevEco-Studio.app/Contents/tools/hvigor/hvigor.js'
    );
  }
  if (process.platform === 'win32') {
    candidates.push(
      'C:\\Program Files\\Huawei\\DevEco Studio\\tools\\hvigor\\bin\\hvigor.js',
      'C:\\Program Files\\Huawei\\DevEco Studio\\tools\\hvigor\\hvigor.js'
    );
  }

  // 4. 华为 command-line-tools（Linux CI 常见布局）
  if (process.env.DEVECO_COMMAND_LINE_TOOLS_HOME) {
    const t = process.env.DEVECO_COMMAND_LINE_TOOLS_HOME;
    candidates.push(
      path.join(t, 'hvigor', 'bin', 'hvigor.js'),
      path.join(t, 'hvigor', 'hvigor.js'),
      path.join(t, 'bin', 'hvigor', 'hvigor.js')
    );
  }
  const clt = [
    '/opt/command-line-tools', '/opt/DevEco-Studio/tools',
    path.join(os.homedir(), 'command-line-tools'),
    path.join(os.homedir(), 'DevEco-Studio', 'tools')
  ];
  for (const base of clt) {
    candidates.push(
      path.join(base, 'hvigor', 'bin', 'hvigor.js'),
      path.join(base, 'hvigor', 'hvigor.js')
    );
  }

  // 5. 用户目录 hvigor 缓存
  candidates.push(
    path.join(os.homedir(), '.hvigor', 'wrapper', 'tools', 'node_modules', '@ohos', 'hvigor', 'bin', 'hvigor.js'),
    path.join(os.homedir(), '.hvigor', 'wrapper', 'tools', 'node_modules', '@ohos', 'hvigor', 'hvigor.js')
  );

  for (const c of candidates) {
    if (exists(c)) {
      return c;
    }
  }
  return null;
}

const entry = findHvigorEntry();
if (!entry) {
  console.error('');
  console.error('[hvigorw] 未找到 hvigor。请任选其一：');
  console.error('  1) 用 DevEco Studio 5.x 打开 harmony/ 工程构建（IDE 自带 hvigor）；');
  console.error('  2) 在 harmony/ 下执行 `ohpm install --all` 安装 hvigor 依赖后再运行 hvigorw；');
  console.error('  3) 设置 HVIGOR_HOME 指向华为 command-line-tools 的 hvigor 目录。');
  console.error('提示：@ohos/hvigor 发行包在华为 ohpm 仓库（repo.harmonyos.com/ohpm）');
  console.error('与 OpenHarmony 公共仓库（ohpm.openharmony.cn），npmjs 上没有同名包。');
  console.error('');
  process.exit(1);
}

console.log('[hvigorw] 使用 hvigor 入口：' + entry);
const result = spawnSync(process.execPath, [entry].concat(args).concat(['--project-dir', projectDir]), {
  stdio: 'inherit'
});
process.exit(result.status === null ? 1 : result.status);
