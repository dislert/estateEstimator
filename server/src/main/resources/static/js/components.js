import { $, escape } from './ui.js';

let currentDialog = null;

// Native dialog provides keyboard focus trapping; its contents are fully styled.
export function askConfirm({ title, message, confirmLabel = 'Confirm', danger = false, signal }) {
    if (signal?.aborted || currentDialog) return Promise.resolve(false);

    return new Promise(resolve => {
        const previousFocus = document.activeElement;
        const dialog = document.createElement('dialog');
        dialog.className = 'action-dialog';
        dialog.setAttribute('aria-labelledby', 'action-dialog-title');
        dialog.setAttribute('aria-describedby', 'action-dialog-description');
        dialog.innerHTML = `
            <form method="dialog" class="dialog-body">
                <div class="dialog-icon" aria-hidden="true">${danger ? '!' : '?'}</div>
                <h2 id="action-dialog-title">${escape(title)}</h2>
                <p id="action-dialog-description">${escape(message)}</p>
                <div class="dialog-actions">
                    <button class="secondary" value="cancel" autofocus>Cancel</button>
                    <button class="${danger ? 'danger-button' : 'confirm-button'}" value="confirm">${escape(confirmLabel)}</button>
                </div>
            </form>`;

        currentDialog = dialog;
        const abort = () => {
            if (dialog.open) dialog.close('cancel');
        };
        dialog.addEventListener('cancel', event => {
            event.preventDefault();
            dialog.close('cancel');
        });
        dialog.addEventListener('close', () => {
            const accepted = dialog.returnValue === 'confirm' && !signal?.aborted;
            signal?.removeEventListener('abort', abort);
            dialog.remove();
            currentDialog = null;
            if (previousFocus?.isConnected && !previousFocus.disabled) previousFocus.focus();
            resolve(accepted);
        }, { once: true });
        document.body.append(dialog);
        dialog.showModal();
        signal?.addEventListener('abort', abort, { once: true });
    });
}

export function toast(message) {
    let region = $('#toast-region');
    if (!region) {
        region = document.createElement('div');
        region.id = 'toast-region';
        region.className = 'toast-region';
        region.setAttribute('role', 'status');
        region.setAttribute('aria-live', 'polite');
        document.body.append(region);
    }
    const item = document.createElement('div');
    item.className = 'toast';
    item.innerHTML = '<span class="toast-check" aria-hidden="true">✓</span><span>' +
        escape(message) + '</span><button type="button" class="toast-close" aria-label="Dismiss notification">×</button>';
    region.append(item);
    const remove = () => {
        clearTimeout(timer);
        item.remove();
    };
    const timer = setTimeout(remove, 5500);
    item.querySelector('button').onclick = remove;
}

// Each uploader holds a single real File, as required by the existing multipart endpoint.
const fileTypes = {
    image: {
        accept: '.jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp',
        extensions: ['jpg', 'jpeg', 'png', 'webp'],
        mime: ['image/jpeg', 'image/png', 'image/webp'],
        hint: 'JPG, PNG or WEBP'
    },
    csv: {
        accept: '.csv,text/csv',
        extensions: ['csv'],
        mime: ['text/csv', 'application/csv', 'text/plain', 'application/vnd.ms-excel', 'application/octet-stream'],
        hint: 'CSV file'
    }
};
export function validFile(file, kind) {
    const config = fileTypes[kind];
    const extension = file?.name?.split('.').pop()?.toLowerCase();
    return Boolean(config && file && file.size > 0 && config.extensions.includes(extension) &&
        (!file.type || config.mime.includes(file.type.toLowerCase())));
}

export function filePickerMarkup(kind) {
    const config = fileTypes[kind];
    return `
        <div class="file-picker" data-file-picker>
            <div class="file-drop">
                <input class="file-native" type="file" name="file" accept="${config.accept}" aria-label="Choose ${kind === 'image' ? 'photo' : 'CSV file'}">
                <span class="file-symbol" aria-hidden="true">↑</span>
                <strong>Drag and drop your ${kind === 'image' ? 'photo' : 'CSV file'} here</strong>
                <small>${config.hint} · one file at a time</small>
                <button type="button" class="secondary file-choose">Choose file</button>
            </div>
            <div class="file-selected" hidden>
                <img class="file-preview" alt="Selected photo" hidden>
                <div class="file-info"><strong class="file-name"></strong><small class="file-size"></small></div>
                <button type="button" class="secondary file-clear" aria-label="Remove selected file">Remove</button>
            </div>
            <p class="file-error" role="alert" hidden></p>
            <p class="file-progress" role="status" hidden>Uploading…</p>
        </div>`;
}

export function mountFilePicker(form, kind) {
    const root = $('[data-file-picker]', form);
    const input = $('.file-native', root);
    const choose = $('.file-choose', root);
    const selected = $('.file-selected', root);
    const preview = $('.file-preview', root);
    const clear = $('.file-clear', root);
    const error = $('.file-error', root);
    const progress = $('.file-progress', root);
    const drop = $('.file-drop', root);
    let file = null;
    let previewUrl = '';
    let locked = false;
    let busy = false;

    function clearPreview() {
        if (previewUrl) URL.revokeObjectURL(previewUrl);
        previewUrl = '';
        preview.removeAttribute('src');
        preview.hidden = true;
    }
    function display() {
        clearPreview();
        selected.hidden = !file;
        if (file) {
            $('.file-name', root).textContent = file.name;
            $('.file-size', root).textContent = formatFileSize(file.size);
            if (kind === 'image') {
                previewUrl = URL.createObjectURL(file);
                preview.src = previewUrl;
                preview.hidden = false;
            }
        }
        root.classList.toggle('file-locked', locked || busy);
        choose.disabled = clear.disabled = input.disabled = locked || busy;
        progress.hidden = !busy;
        root.setAttribute('aria-busy', String(busy));
    }
    function setError(message) {
        error.textContent = message;
        error.hidden = !message;
    }
    function selectFile(files) {
        if (locked || busy) return;
        file = null;
        input.value = '';
        setError('');
        if (files.length > 1) {
            setError('Choose one file at a time.');
        } else if (files.length === 1) {
            if (!validFile(files[0], kind)) setError('Unsupported or empty file. Choose ' + fileTypes[kind].hint + '.');
            else file = files[0];
        }
        display();
    }

    // Copy the File before resetting the native input. The multipart body is built explicitly.
    input.onchange = () => selectFile(Array.from(input.files));
    choose.onclick = () => input.click();
    clear.onclick = () => selectFile([]);
    drop.ondragover = event => {
        event.preventDefault();
        if (!locked && !busy) drop.classList.add('drag-over');
    };
    drop.ondragleave = event => {
        if (!drop.contains(event.relatedTarget)) drop.classList.remove('drag-over');
    };
    drop.ondrop = event => {
        event.preventDefault();
        drop.classList.remove('drag-over');
        selectFile(Array.from(event.dataTransfer.files));
    };
    form.addEventListener('reset', () => {
        file = null;
        setError('');
        display();
    });

    return {
        payload() {
            if (!file) {
                setError('Choose a file first.');
                return null;
            }
            const data = new FormData();
            data.append('file', file, file.name);
            return data;
        },
        setLocked(value) {
            locked = value;
            display();
        },
        setBusy(value) {
            busy = value;
            display();
        },
        dispose() {
            clearPreview();
        }
    };
}

function formatFileSize(bytes) {
    return bytes < 1024 * 1024
        ? Math.max(1, Math.round(bytes / 1024)) + ' KB'
        : (bytes / (1024 * 1024)).toFixed(1) + ' MB';
}
