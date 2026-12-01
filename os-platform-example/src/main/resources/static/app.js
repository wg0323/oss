'use strict';

const BIZ_KEY_PREFIX = 'os-example-biz:';
const PART_BATCH_SIZE = 50;
const PART_CONCURRENCY = 4;
const DOWNLOAD_EXPIRES_SECONDS = 300;

const state = {
  file: null,
  fileId: null,
  running: false,
};

const elements = {
  configList: document.getElementById('config-list'),
  uploadForm: document.getElementById('upload-form'),
  fileInput: document.getElementById('file-input'),
  visibilitySelect: document.getElementById('visibility'),
  bizKeyInput: document.getElementById('biz-key'),
  sha256Input: document.getElementById('sha256'),
  startButton: document.getElementById('start-button'),
  abortButton: document.getElementById('abort-button'),
  progress: document.getElementById('progress'),
  status: document.getElementById('status'),
  currentFileId: document.getElementById('current-file-id'),
  publicUrlInfo: document.getElementById('public-url-info'),
  publicUrlLink: document.getElementById('current-public-url'),
  downloadForm: document.getElementById('download-form'),
  fileIdInput: document.getElementById('file-id'),
  dispositionSelect: document.getElementById('disposition'),
  downloadResult: document.getElementById('download-result'),
  log: document.getElementById('log'),
};

function formatBytes(value) {
  const bytes = Number(value) || 0;
  if (bytes < 1024) {
    return bytes + ' B';
  }
  const units = ['KiB', 'MiB', 'GiB', 'TiB'];
  let size = bytes / 1024;
  let index = 0;
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024;
    index += 1;
  }
  return size.toFixed(2) + ' ' + units[index];
}

function log(message) {
  const line = '[' + new Date().toLocaleTimeString() + '] ' + message;
  elements.log.textContent = line + '\n' + elements.log.textContent;
}

function setStatus(message) {
  elements.status.textContent = message;
}

function showPublicUrl(meta) {
  if (!meta || !meta.publicUrl) {
    return;
  }
  elements.publicUrlInfo.classList.remove('is-hidden');
  elements.publicUrlLink.href = meta.publicUrl;
  elements.publicUrlLink.textContent = meta.publicUrl;
  log('公开直链：' + meta.publicUrl);
}

function resetPublicUrl() {
  elements.publicUrlInfo.classList.add('is-hidden');
  elements.publicUrlLink.href = '#';
  elements.publicUrlLink.textContent = '—';
}

function showError(error) {
  const details = [error.message];
  if (error.code !== null && error.code !== undefined) {
    details.push('code=' + error.code);
  }
  if (error.requestId) {
    details.push('requestId=' + error.requestId);
  }
  const message = '失败：' + details.join(' | ');
  setStatus(message);
  log(message);
}

function updateProgress(loaded, total) {
  const safeTotal = Number(total) || 0;
  const safeLoaded = Math.max(0, Math.min(Number(loaded) || 0, safeTotal));
  const percent = safeTotal > 0 ? Math.round((safeLoaded / safeTotal) * 100) : 0;
  elements.progress.value = percent;
  setStatus('已传输 ' + formatBytes(safeLoaded) + ' / ' + formatBytes(safeTotal)
    + '（' + percent + '%）');
}

async function fetchJson(url, options) {
  const response = await fetch(url, options);
  const text = await response.text();
  let body = null;
  if (text) {
    try {
      body = JSON.parse(text);
    } catch (error) {
      body = { message: text };
    }
  }
  if (!response.ok) {
    const message = body && body.message ? body.message : 'HTTP ' + response.status;
    const failure = new Error(message);
    failure.code = body ? body.code : null;
    failure.requestId = body ? body.requestId : null;
    throw failure;
  }
  return body;
}

function postJson(url, payload) {
  return fetchJson(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

function appendDefinition(term, description) {
  const dt = document.createElement('dt');
  dt.textContent = term;
  const dd = document.createElement('dd');
  dd.textContent = description;
  elements.configList.appendChild(dt);
  elements.configList.appendChild(dd);
}

async function loadConfig() {
  try {
    const config = await fetchJson('/example/config');
    elements.configList.textContent = '';
    appendDefinition('普通上传阈值', formatBytes(config.multipartThreshold));
    appendDefinition('单文件上限', formatBytes(config.maxFileSize));
    appendDefinition('秒传', config.instantUploadEnabled ? '开启' : '关闭');
    appendDefinition('MIME 白名单', (config.allowedTypes || []).join(', '));
  } catch (error) {
    showError(error);
  }
}

function bizKeyForFile(file, visibility) {
  const storageKey = BIZ_KEY_PREFIX + visibility + ':' + file.name + ':' + file.size;
  try {
    const stored = window.localStorage.getItem(storageKey);
    if (stored) {
      return stored;
    }
    const generated = 'demo-' + Date.now().toString(36)
      + '-' + Math.random().toString(36).slice(2, 10);
    window.localStorage.setItem(storageKey, generated);
    return generated;
  } catch (error) {
    return 'demo-' + Date.now().toString(36);
  }
}

function handleFileChange() {
  const file = elements.fileInput.files[0] || null;
  state.file = file;
  state.fileId = null;
  elements.currentFileId.textContent = '—';
  elements.abortButton.disabled = true;
  resetPublicUrl();
  if (!file) {
    return;
  }
  const bizKey = bizKeyForFile(file, elements.visibilitySelect.value);
  elements.bizKeyInput.value = bizKey;
  setStatus('已选择 ' + file.name + '（' + formatBytes(file.size) + '）');
  log('选择文件 ' + file.name + '，bizKey=' + bizKey);
}

function handleVisibilityChange() {
  if (!state.file) {
    return;
  }
  state.fileId = null;
  elements.currentFileId.textContent = '—';
  elements.abortButton.disabled = true;
  resetPublicUrl();
  const visibility = elements.visibilitySelect.value;
  const bizKey = bizKeyForFile(state.file, visibility);
  elements.bizKeyInput.value = bizKey;
  setStatus('可见性已切为 ' + visibility + '，将使用新的 bizKey');
  log('切换可见性 visibility=' + visibility + ' bizKey=' + bizKey);
}

function buildUploadRequest(file) {
  const request = {
    fileName: file.name,
    size: file.size,
    contentType: file.type || 'application/octet-stream',
  };
  const bizKey = elements.bizKeyInput.value.trim();
  if (bizKey) {
    request.bizKey = bizKey;
  }
  const sha256 = elements.sha256Input.value.trim();
  if (sha256) {
    request.sha256 = sha256;
  }
  request.visibility = elements.visibilitySelect.value;
  return request;
}

function normalizeEtag(etag) {
  return etag.trim().replace(/^"|"$/g, '');
}

function putObject(url, headers, blob, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('PUT', url, true);
    Object.keys(headers).forEach((name) => {
      xhr.setRequestHeader(name, headers[name]);
    });
    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable) {
        onProgress(event.loaded);
      }
    };
    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        const etag = xhr.getResponseHeader('ETag');
        resolve(etag ? normalizeEtag(etag) : null);
        return;
      }
      reject(new Error('PUT 失败 HTTP ' + xhr.status + '：' + xhr.responseText));
    };
    xhr.onerror = () => {
      reject(new Error('PUT 网络错误'));
    };
    xhr.send(blob);
  });
}

async function runLimited(tasks, limit) {
  const queue = tasks.slice();
  const workers = [];
  const workerCount = Math.min(limit, queue.length);
  for (let index = 0; index < workerCount; index += 1) {
    workers.push((async () => {
      while (queue.length > 0) {
        const task = queue.shift();
        await task();
      }
    })());
  }
  await Promise.all(workers);
}

async function uploadSimple(view) {
  setStatus('普通上传中…');
  await putObject(view.uploadUrl, view.headers || {}, state.file, (loaded) => {
    updateProgress(loaded, state.file.size);
  });
  const confirmUrl = '/example/uploads/' + encodeURIComponent(state.fileId) + '/confirm';
  const meta = await postJson(confirmUrl, {});
  updateProgress(state.file.size, state.file.size);
  elements.abortButton.disabled = true;
  log('普通上传确认完成 status=' + meta.status);
  setStatus('上传完成：' + meta.fileId);
  showPublicUrl(meta);
}

async function completeMultipart(fileId, partCount, uploaded) {
  const parts = [];
  for (let number = 1; number <= partCount; number += 1) {
    const etag = uploaded.get(number);
    if (!etag) {
      throw new Error('分片 ' + number + ' 尚未上传');
    }
    parts.push({ partNumber: number, etag: etag });
  }
  setStatus('提交完成…');
  const meta = await postJson('/example/uploads/' + encodeURIComponent(fileId) + '/complete',
    { parts: parts });
  updateProgress(state.file.size, state.file.size);
  elements.abortButton.disabled = true;
  log('分片上传完成 status=' + meta.status + ' size=' + meta.size);
  setStatus('上传完成：' + meta.fileId);
  showPublicUrl(meta);
}

async function uploadMultipart(view) {
  const file = state.file;
  const fileId = state.fileId;
  const partSize = view.partSize;
  const partCount = view.partCount;
  if (!partSize || !partCount) {
    throw new Error('分片初始化缺少 partSize/partCount');
  }
  const partsView = await fetchJson('/example/uploads/' + encodeURIComponent(fileId) + '/parts');
  const uploaded = new Map();
  let completedBytes = 0;
  (partsView.uploaded || []).forEach((part) => {
    if (part.etag) {
      uploaded.set(part.partNumber, part.etag);
    }
    completedBytes += Number(part.size || 0);
  });
  updateProgress(completedBytes, file.size);
  const missing = partsView.missing || [];
  log('分片进度：已传 ' + uploaded.size + ' 片，缺失 ' + missing.length + ' 片');
  if (missing.length === 0) {
    await completeMultipart(fileId, partCount, uploaded);
    return;
  }
  const loadedByPart = new Map();
  const report = () => {
    let loaded = completedBytes;
    loadedByPart.forEach((value) => {
      loaded += value;
    });
    updateProgress(loaded, file.size);
  };
  for (let index = 0; index < missing.length; index += PART_BATCH_SIZE) {
    const batch = missing.slice(index, index + PART_BATCH_SIZE);
    const urls = await postJson('/example/uploads/' + encodeURIComponent(fileId) + '/parts/presign',
      { partNumbers: batch });
    const tasks = urls.map((part) => async () => {
      const start = (part.partNumber - 1) * partSize;
      const end = Math.min(start + partSize, file.size);
      const partBytes = end - start;
      const etag = await putObject(part.url, {}, file.slice(start, end), (loaded) => {
        loadedByPart.set(part.partNumber, Math.min(loaded, partBytes));
        report();
      });
      if (!etag) {
        throw new Error('分片 ' + part.partNumber
          + ' 响应缺少 ETag，请检查桶 CORS ExposeHeaders 是否包含 ETag');
      }
      uploaded.set(part.partNumber, etag);
      loadedByPart.delete(part.partNumber);
      completedBytes += partBytes;
      report();
    });
    await runLimited(tasks, PART_CONCURRENCY);
  }
  await completeMultipart(fileId, partCount, uploaded);
}

async function startUpload(event) {
  event.preventDefault();
  if (state.running) {
    return;
  }
  if (!state.file) {
    showError(new Error('请先选择文件'));
    return;
  }
  state.running = true;
  elements.startButton.disabled = true;
  elements.abortButton.disabled = true;
  try {
    const view = await postJson('/example/uploads', buildUploadRequest(state.file));
    state.fileId = view.fileId;
    elements.currentFileId.textContent = view.fileId;
    elements.fileIdInput.value = view.fileId;
    log('建立上传 fileId=' + view.fileId + ' channel=' + view.channel
      + ' instant=' + view.instant + ' visibility=' + elements.visibilitySelect.value);
    if (view.instant) {
      updateProgress(state.file.size, state.file.size);
      setStatus('无需上传（秒传或 bizKey 已可用）：' + view.fileId);
      const meta = await fetchJson('/example/uploads/' + encodeURIComponent(view.fileId));
      showPublicUrl(meta);
      return;
    }
    elements.abortButton.disabled = false;
    if (view.channel === 'SIMPLE') {
      await uploadSimple(view);
    } else {
      await uploadMultipart(view);
    }
  } catch (error) {
    showError(error);
  } finally {
    state.running = false;
    elements.startButton.disabled = false;
  }
}

async function abortUpload() {
  if (!state.fileId) {
    showError(new Error('当前没有上传会话'));
    return;
  }
  try {
    const abortUrl = '/example/uploads/' + encodeURIComponent(state.fileId) + '/abort';
    const result = await postJson(abortUrl, {});
    elements.abortButton.disabled = true;
    log('会话已放弃 status=' + result.status);
    setStatus('会话已放弃：' + state.fileId);
  } catch (error) {
    showError(error);
  }
}

async function requestDownloadUrl(event) {
  event.preventDefault();
  const fileId = elements.fileIdInput.value.trim();
  if (!fileId) {
    showError(new Error('请填写 fileId'));
    return;
  }
  try {
    const result = await postJson('/example/download-url', {
      fileId: fileId,
      expires: DOWNLOAD_EXPIRES_SECONDS,
      disposition: elements.dispositionSelect.value,
    });
    elements.downloadResult.textContent = '';
    const link = document.createElement('a');
    link.href = result.url;
    link.textContent = result.expiresAt
      ? '打开下载链接（' + result.expiresAt + ' 过期）'
      : '打开公开直链（永久有效）';
    link.target = '_blank';
    link.rel = 'noopener';
    elements.downloadResult.appendChild(link);
    log(result.expiresAt
      ? '下载 URL 已签发，' + result.expiresAt + ' 过期'
      : '公开直链已返回，永久有效');
  } catch (error) {
    showError(error);
  }
}

elements.fileInput.addEventListener('change', handleFileChange);
elements.visibilitySelect.addEventListener('change', handleVisibilityChange);
elements.uploadForm.addEventListener('submit', startUpload);
elements.abortButton.addEventListener('click', abortUpload);
elements.downloadForm.addEventListener('submit', requestDownloadUrl);
loadConfig();
