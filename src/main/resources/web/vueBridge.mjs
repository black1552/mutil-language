// Multi Language 的 Vue LSP 桥接脚本。
//
// 它在 LSP4IJ 与 @vue/language-server 3.x（混合模式）之间转发 LSP 消息，并启动一个带
// @vue/typescript-plugin 的 tsserver：
//
//   LSP4IJ  <--LSP-->  vueBridge  <--LSP-->  vue-language-server (Volar 3.4.1)
//                         |  ^
//                         v  |
//                    tsserver（项目 TypeScript + @vue/typescript-plugin）
//
// Volar 3.x 混合模式不会自己运行 TypeScript；它通过 `tsserver/request` 通知把
// `_vue:projectInfo`、`_vue:getComponentMeta`、`_vue:encodedSemanticClassifications-full`
// 等命令交给编辑器，由编辑器转发给装有 @vue/typescript-plugin 的 tsserver，再通过
// `tsserver/response` 把结果送回 Volar。LSP4IJ 不认识这些自定义通知，因此本脚本
// 承担这层桥接，使 Volar 3.4.1 的组件属性补全、模板悬停、语义 token 和混合模式
// TypeScript 能力可以在 LSP4IJ 中工作。
//
// 注意两个协议细节：
//  * Volar 的通知参数按一个数组参数发送（tsserver/request 的 params 是 [[id, command, args]]）；
//    回送给 Volar 的 tsserver/response 也必须是 [[id, result]] 这种嵌套形式。
//  * tsserver 的 stdin 接受按行分隔的 JSON，但 stdout 输出 Content-Length 帧，因此输入输出
//    要分别按两种方式处理。
//
// 维护时可用 `--debug-log <文件>` 打开详细日志（记录 tsserver 命令与 LSP 消息）。

import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const argv = process.argv.slice(2);
function getArg(name, def = null) {
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === name && i + 1 < argv.length) return argv[i + 1];
    if (argv[i].startsWith(name + '=')) return argv[i].slice(name.length + 1);
  }
  return def;
}

const tsdk = getArg('--tsdk');
const vueServer = getArg('--vue-server');
const pluginProbe = getArg('--plugin-probe');
const projectRoot = getArg('--root', process.cwd());
const debugFile = getArg('--debug-log');

if (!tsdk || !vueServer || !pluginProbe) {
  console.error(
    '[multi-language-vue-bridge] usage: vueBridge.mjs --tsdk <typescript/lib> ' +
      '--vue-server <vue-language-server.js> --plugin-probe <dir> [--root <project>] [--debug-log <file>]',
  );
  process.exit(2);
}

let debugEnabled = false;
try {
  if (debugFile) {
    fs.mkdirSync(path.dirname(debugFile), { recursive: true });
    fs.writeFileSync(debugFile, '', 'utf8');
    debugEnabled = true;
  }
} catch {
  debugEnabled = false;
}
function debug(message) {
  if (!debugEnabled) return;
  try {
    fs.appendFileSync(debugFile, `${new Date().toISOString()} ${message}\n`, 'utf8');
  } catch {
    // 调试日志失败不能影响语言服务。
  }
}

// ---------------------------------------------------------------------------------------------
// LSP 帧（Content-Length）读写辅助
// ---------------------------------------------------------------------------------------------
function makeLspReader(stream, onMessage) {
  let buffer = Buffer.alloc(0);
  stream.on('data', (chunk) => {
    buffer = Buffer.concat([buffer, chunk]);
    for (;;) {
      const headerEnd = buffer.indexOf('\r\n\r\n');
      if (headerEnd < 0) return;
      const header = buffer.subarray(0, headerEnd).toString('ascii');
      const match = /Content-Length:\s*(\d+)/i.exec(header);
      if (!match) {
        buffer = buffer.subarray(headerEnd + 4);
        continue;
      }
      const length = Number(match[1]);
      if (buffer.length < headerEnd + 4 + length) return;
      const body = buffer.subarray(headerEnd + 4, headerEnd + 4 + length).toString('utf8');
      buffer = buffer.subarray(headerEnd + 4 + length);
      try {
        onMessage(JSON.parse(body));
      } catch (error) {
        debug(`cannot parse message: ${error}`);
      }
    }
  });
}

function writeLsp(stream, message) {
  const body = Buffer.from(JSON.stringify(message), 'utf8');
  stream.write(`Content-Length: ${body.length}\r\n\r\n`);
  stream.write(body);
}

function isMirroredDocument(file) {
  return /\.(vue|ts|tsx|mts|cts|js|jsx|mjs|cjs)$/i.test(file);
}

function filePathFromUri(uri) {
  if (typeof uri !== 'string' || !uri.startsWith('file:')) return null;
  try {
    return fileURLToPath(uri);
  } catch {
    const plain = decodeURIComponent(uri.replace(/^file:\/\/\/?/i, ''));
    return /^[a-zA-Z]:/.test(plain) ? plain : `/${plain}`;
  }
}

function offsetAt(text, position) {
  let line = 0;
  let offset = 0;
  while (line < position.line) {
    const next = text.indexOf('\n', offset);
    if (next < 0) return text.length;
    offset = next + 1;
    line++;
  }
  return Math.min(offset + position.character, text.length);
}

// 将 LSP 的 contentChanges（完整文本或增量 range）应用到旧文本。
function applyLspChanges(oldText, changes) {
  let text = oldText;
  for (const change of changes || []) {
    if (!change.range) {
      text = change.text ?? '';
      continue;
    }
    const start = offsetAt(text, change.range.start);
    const end = offsetAt(text, change.range.end);
    text = text.slice(0, start) + (change.text ?? '') + text.slice(end);
  }
  return text;
}

// tsserver 的 updateOpen.changedFiles 使用从 1 开始的 line/offset。
function tsserverEndPosition(text) {
  const lines = text.split('\n');
  const last = (lines[lines.length - 1] ?? '').replace(/\r$/, '');
  return { line: lines.length, offset: last.length + 1 };
}

// ---------------------------------------------------------------------------------------------
// 启动 Volar 3.x（混合模式）和带 @vue/typescript-plugin 的 tsserver
// ---------------------------------------------------------------------------------------------
const childEnv = { ...process.env };
const volar = spawn(process.execPath, [vueServer, `--tsdk=${tsdk}`, '--stdio'], {
  cwd: projectRoot,
  env: childEnv,
  stdio: ['pipe', 'pipe', 'pipe'],
  windowsHide: true,
});

const tsserverJs = path.join(tsdk, 'tsserver.js');
// tsserver 会从这些位置寻找全局插件；@vue/typescript-plugin 通常嵌套安装于
// @vue/language-server/node_modules 下，因此把包目录本身及其 node_modules 都传进去。
const probePaths = pluginProbe
  .split(',')
  .map((value) => value.trim())
  .filter(Boolean)
  .flatMap((value) => [value, path.join(value, 'node_modules')])
  .join(',');
const tsserver = spawn(
  process.execPath,
  [
    tsserverJs,
    '--globalPlugins', '@vue/typescript-plugin',
    '--pluginProbeLocations', probePaths,
    '--allowLocalPluginLoads',
  ],
  {
    cwd: projectRoot,
    env: childEnv,
    stdio: ['pipe', 'pipe', 'pipe'],
    windowsHide: true,
  },
);

let shuttingDown = false;
let tsSequence = 0;
const pendingTsRequests = new Map();
const openedDocuments = new Map();

function shutdown(exitCode) {
  if (shuttingDown) return;
  shuttingDown = true;
  for (const pending of pendingTsRequests.values()) clearTimeout(pending.timer);
  pendingTsRequests.clear();
  try { volar.stdin.end(); } catch { /* ignore */ }
  try { tsserver.stdin.end(); } catch { /* ignore */ }
  setTimeout(() => {
    try { volar.kill(); } catch { /* ignore */ }
    try { tsserver.kill(); } catch { /* ignore */ }
    process.exit(exitCode);
  }, 150);
}

// Volar 期望收到 [[id, result]] 形式的 tsserver/response 通知。
function sendTsResponseToVolar(id, body) {
  writeLsp(volar.stdin, {
    jsonrpc: '2.0',
    method: 'tsserver/response',
    params: [[id, body]],
  });
}

function sendTsRequest(id, command, args) {
  const sequence = ++tsSequence;
  // 如果 tsserver 因为项目过大、插件异常等原因一直没有回应，超时返回 null，
  // 避免 Volar 的请求永远挂起。
  const timer = setTimeout(() => {
    if (pendingTsRequests.delete(sequence)) {
      debug(`tsserver request timeout: ${command}`);
      sendTsResponseToVolar(id, null);
    }
  }, 120000);
  pendingTsRequests.set(sequence, { kind: 'volar', id, timer });
  debug(`TS REQ ${sequence} ${command} ${JSON.stringify(args)?.slice(0, 240)}`);
  tsserver.stdin.write(JSON.stringify({ seq: sequence, type: 'request', command, arguments: args }) + '\n');
}

// ---------------------------------------------------------------------------------------------
// Ctrl+B（Go to Declaration / Definition / Type Definition / Implementation）
//
// Volar 3.4.1 的 LSP 定义请求返回空列表（在混合模式下，跨脚本/模板的定义由带
// @vue/typescript-plugin 的 tsserver 提供，VSCode 的 TS 扩展直接负责这一部分）。
// LSP4IJ 的 GotoDeclarationHandler 只会发送 `textDocument/definition` 并等待响应，因此
// 这里直接拦截定义类请求，向 tsserver 查询后转换成 LSP Location[] 返回。
// ---------------------------------------------------------------------------------------------
const NAVIGATION_METHODS = new Map([
  ['textDocument/definition', 'definition'],
  ['textDocument/declaration', 'definition'],
  ['textDocument/typeDefinition', 'typeDefinition'],
  ['textDocument/implementation', 'implementation'],
]);

function writeLspResponse(id, result) {
  try {
    writeLsp(process.stdout, { jsonrpc: '2.0', id, result });
  } catch (error) {
    debug(`cannot write LSP response: ${error}`);
  }
}

function sendTsNavigationRequest(lspId, command, args) {
  const sequence = ++tsSequence;
  // 定义请求必须有上限，否则 tsserver 未就绪时 Ctrl+B 会一直显示“正在解析引用…”。
  const timer = setTimeout(() => {
    if (pendingTsRequests.delete(sequence)) {
      debug(`tsserver navigation timeout: ${command}`);
      writeLspResponse(lspId, []);
    }
  }, 30000);
  pendingTsRequests.set(sequence, { kind: 'lsp', lspId, timer });
  debug(`TS NAV REQ ${sequence} ${command} ${JSON.stringify(args)?.slice(0, 200)}`);
  tsserver.stdin.write(JSON.stringify({ seq: sequence, type: 'request', command, arguments: args }) + '\n');
}

function tsLocationToLsp(location) {
  if (!location || typeof location !== 'object') return null;
  const file = location.file ?? location.fileName;
  const start = location.start ?? location.targetSelectionRange?.start ?? location.targetRange?.start;
  const end = location.end ?? location.targetSelectionRange?.end ?? location.targetRange?.end;
  if (!file || !start || !end) return null;
  let uri;
  try {
    uri = pathToFileURL(path.resolve(file)).href;
  } catch {
    return null;
  }
  // tsserver 的 line/offset 从 1 开始；LSP 的 line/character 从 0 开始。
  const line = Math.max(0, Number(start.line) - 1);
  const character = Math.max(0, Number(start.offset) - 1);
  const endLine = Math.max(0, Number(end.line) - 1);
  const endCharacter = Math.max(0, Number(end.offset) - 1);
  return {
    uri,
    range: {
      start: { line, character },
      end: { line: endLine, character: endCharacter },
    },
  };
}

function tsNavigationResponseToLsp(body) {
  const items = Array.isArray(body)
    ? body
    : Array.isArray(body?.definitions)
      ? body.definitions
      : [];
  const seen = new Set();
  const locations = [];
  for (const item of items) {
    const location = tsLocationToLsp(item);
    if (!location) continue;
    const key = `${location.uri}:${location.range.start.line}:${location.range.start.character}`;
    if (seen.has(key)) continue;
    seen.add(key);
    locations.push(location);
  }
  return locations;
}

function handleNavigationRequest(message) {
  if (!message || message.id === undefined || typeof message.method !== 'string') return false;
  const command = NAVIGATION_METHODS.get(message.method);
  if (!command) return false;
  const params = message.params ?? {};
  const file = filePathFromUri(params.textDocument?.uri);
  const position = params.position;
  if (!file || !position || typeof position.line !== 'number' || typeof position.character !== 'number') {
    writeLspResponse(message.id, []);
    return true;
  }
  if (!isMirroredDocument(file)) {
    writeLspResponse(message.id, []);
    return true;
  }
  sendTsNavigationRequest(message.id, command, {
    file: path.resolve(file),
    line: position.line + 1,
    offset: position.character + 1,
  });
  return true;
}

// tsserver 的 stdout 是 Content-Length 帧，但 stdin 需要按行分隔的 JSON。
makeLspReader(tsserver.stdout, (message) => {
  if (message.type === 'response') {
    const pending = pendingTsRequests.get(message.request_seq);
    if (!pending) return;
    pendingTsRequests.delete(message.request_seq);
    clearTimeout(pending.timer);
    if (pending.kind === 'lsp') {
      const body = message.success ? tsNavigationResponseToLsp(message.body) : [];
      debug(
        `TS NAV RESP ${message.request_seq} ${message.command} success=${message.success} ` +
          `locations=${body.length} message=${message.message ?? ''}`,
      );
      writeLspResponse(pending.lspId, body);
      return;
    }
    if (debugEnabled && (message.command?.startsWith?.('_vue:') || !message.success)) {
      debug(
        `TS RESP ${message.request_seq} ${message.command} success=${message.success} ` +
          `message=${message.message ?? ''} body=${JSON.stringify(message.body)?.slice(0, 240)}`,
      );
    }
    sendTsResponseToVolar(pending.id, message.success ? message.body : null);
  }
});

tsserver.stderr.on('data', (data) => {
  debug(`TS STDERR ${data.toString('utf8').slice(0, 1200)}`);
});

tsserver.on('exit', (code, signal) => {
  debug(`tsserver exited code=${code} signal=${signal}`);
  if (!shuttingDown) shutdown(code === 0 ? 0 : 1);
});
tsserver.on('error', (error) => {
  debug(`tsserver error: ${error}`);
  if (!shuttingDown) shutdown(1);
});

volar.stderr.on('data', (data) => {
  const text = data.toString('utf8').slice(0, 1200);
  debug(`VOLAR STDERR ${text}`);
});
volar.on('exit', (code, signal) => {
  debug(`volar exited code=${code} signal=${signal}`);
  if (!shuttingDown) shutdown(code === 0 ? 0 : 1);
});
volar.on('error', (error) => {
  debug(`volar error: ${error}`);
  if (!shuttingDown) shutdown(1);
});

// ---------------------------------------------------------------------------------------------
// LSP 客户端 -> Volar；同时把打开/修改/关闭的文档同步给 tsserver，保证未保存内容也参与分析。
// ---------------------------------------------------------------------------------------------
function mirrorDocumentNotification(message) {
  const method = message.method;
  const params = message.params;
  try {
    if (method === 'textDocument/didOpen' && params?.textDocument) {
      const document = params.textDocument;
      const file = filePathFromUri(document.uri);
      if (!file || !isMirroredDocument(file)) return;
      const text = document.text ?? '';
      openedDocuments.set(file, text);
      tsserver.stdin.write(
        JSON.stringify({
          seq: ++tsSequence,
          type: 'request',
          command: 'updateOpen',
          arguments: { openFiles: [{ file, fileContent: text }] },
        }) + '\n',
      );
    } else if (method === 'textDocument/didChange' && params?.textDocument) {
      const document = params.textDocument;
      const file = filePathFromUri(document.uri);
      if (!file || !isMirroredDocument(file)) return;
      const oldText = openedDocuments.get(file);
      const newText = applyLspChanges(oldText ?? '', params.contentChanges || []);
      if (oldText === undefined) {
        openedDocuments.set(file, newText);
        tsserver.stdin.write(
          JSON.stringify({
            seq: ++tsSequence,
            type: 'request',
            command: 'updateOpen',
            arguments: { openFiles: [{ file, fileContent: newText }] },
          }) + '\n',
        );
        return;
      }
      const end = tsserverEndPosition(oldText);
      openedDocuments.set(file, newText);
      tsserver.stdin.write(
        JSON.stringify({
          seq: ++tsSequence,
          type: 'request',
          command: 'updateOpen',
          arguments: {
            changedFiles: [{
              fileName: file,
              textChanges: [{
                start: { line: 1, offset: 1 },
                end,
                newText,
              }],
            }],
          },
        }) + '\n',
      );
    } else if (method === 'textDocument/didClose' && params?.textDocument) {
      const document = params.textDocument;
      const file = filePathFromUri(document.uri);
      if (!file || !openedDocuments.has(file)) return;
      openedDocuments.delete(file);
      tsserver.stdin.write(
        JSON.stringify({
          seq: ++tsSequence,
          type: 'request',
          command: 'updateOpen',
          arguments: { closedFiles: [file] },
        }) + '\n',
      );
    }
  } catch (error) {
    debug(`document sync error: ${error}`);
  }
}

makeLspReader(process.stdin, (message) => {
  debug(`C->V ${JSON.stringify(message).slice(0, 300)}`);
  if (message.method === 'exit') {
    shutdown(0);
    return;
  }
  // 定义类请求交给 tsserver（Volar 3.x 混合模式不提供这些请求的结果）。
  if (handleNavigationRequest(message)) return;
  mirrorDocumentNotification(message);
  try {
    writeLsp(volar.stdin, message);
  } catch (error) {
    debug(`cannot write to volar: ${error}`);
    shutdown(1);
  }
});

// ---------------------------------------------------------------------------------------------
// Volar -> LSP 客户端；拦截 tsserver/request 交给 tsserver。
// ---------------------------------------------------------------------------------------------
makeLspReader(volar.stdout, (message) => {
  debug(`V->C ${JSON.stringify(message).slice(0, 300)}`);
  if (message.method === 'tsserver/request' && Array.isArray(message.params)) {
    // 兼容两种参数形状：[[id, command, args]]（Volar 3.4.1 实际发送）与 [id, command, args]。
    const params = message.params;
    const tuple = params.length === 1 && Array.isArray(params[0]) ? params[0] : params;
    const [id, command, args] = tuple;
    if (typeof command === 'string') {
      sendTsRequest(id, command, args);
    } else {
      debug(`unexpected tsserver/request params: ${JSON.stringify(params).slice(0, 300)}`);
      sendTsResponseToVolar(id, null);
    }
    return;
  }
  try {
    writeLsp(process.stdout, message);
  } catch (error) {
    debug(`cannot write to LSP client: ${error}`);
    shutdown(1);
  }
});

process.stdin.on('end', () => shutdown(0));
process.on('SIGTERM', () => shutdown(0));
process.on('SIGINT', () => shutdown(0));
