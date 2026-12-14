import picker from '@ohos.file.picker';
import fs from '@ohos.file.fs';
import common from '@ohos.app.ability.common';

/**
 * 导出文本文件（操作日志 TXT/CSV）：
 * 1) 优先用 DocumentViewPicker 让用户选择保存位置（Android 版写 Download/DSH-Go 的
 *    HarmonyOS 等价方案，免存储权限）；
 * 2) 用户取消或失败时回退写入应用沙箱 <filesDir>/cip_logs/（路径会提示给用户）。
 * 返回给用户看的提示文案。
 */
export class Export {
  static async saveFile(context: common.UIAbilityContext, fileName: string, content: string): Promise<string> {
    try {
      const dp = new picker.DocumentViewPicker(context);
      const options = new picker.DocumentSaveOptions();
      options.newFileNames = [fileName];
      const uris = await dp.save(options);
      if (uris.length === 0) {
        return '已取消导出';
      }
      const file = fs.openSync(uris[0], fs.OpenMode.WRITE_ONLY | fs.OpenMode.CREATE | fs.OpenMode.TRUNC);
      fs.writeSync(file.fd, content);
      fs.closeSync(file);
      return '日志已导出：' + fileName;
    } catch (e) {
      return Export.saveToSandbox(context, fileName, content, e);
    }
  }

  private static saveToSandbox(context: common.UIAbilityContext, fileName: string,
                               content: string, pickerErr: Object): string {
    try {
      const dir = context.filesDir + '/cip_logs';
      if (!fs.accessSync(dir)) {
        fs.mkdirSync(dir);
      }
      const path = dir + '/' + fileName;
      const file = fs.openSync(path, fs.OpenMode.WRITE_ONLY | fs.OpenMode.CREATE | fs.OpenMode.TRUNC);
      fs.writeSync(file.fd, content);
      fs.closeSync(file);
      return '已保存到应用沙箱：' + path;
    } catch (e2) {
      return '导出失败：' + errMsg(pickerErr);
    }
  }
}

function errMsg(e: Object): string {
  if (e instanceof Error) {
    const msg = e.message;
    if (msg !== undefined && msg.length > 0) {
      return msg;
    }
    return e.name;
  }
  const s = String(e);
  return s.length > 0 ? s : '未知错误';
}
