/// <reference types="vite/client" />
import { getDocument, GlobalWorkerOptions } from 'pdfjs-dist';
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';

GlobalWorkerOptions.workerSrc = workerUrl;

export async function pdfThumbnail(file: File, signal: AbortSignal): Promise<string> {
  signal.throwIfAborted();
  const data = await file.arrayBuffer();
  signal.throwIfAborted();
  const task = getDocument({ data, maxImageSize: 16_000_000, stopAtErrors: true });
  const canvas = document.createElement('canvas');
  let cleanup: Promise<void> | undefined;
  const destroy = () => {
    cleanup ??= task.destroy();
  };
  signal.addEventListener('abort', destroy, { once: true });
  try {
    const pdf = await task.promise;
    const page = await pdf.getPage(1);
    signal.throwIfAborted();
    const { width, height } = page.getViewport({ scale: 1 });
    const viewport = page.getViewport({ scale: 240 / Math.max(width, height) });
    canvas.width = Math.ceil(viewport.width);
    canvas.height = Math.ceil(viewport.height);
    await page.render({ canvas, viewport }).promise;
    return canvas.toDataURL();
  } finally {
    signal.removeEventListener('abort', destroy);
    destroy();
    await cleanup;
    canvas.width = canvas.height = 0;
  }
}
