(() => {
    const dialog = document.getElementById('add-facility-dialog');
    const button = document.getElementById('add-facility-button');
    button.addEventListener('click', () => dialog.showModal());
    document.getElementById('cancel-add-facility').addEventListener('click', () => dialog.close());
    dialog.addEventListener('close', () => button.focus());
    if (dialog.dataset.openOnLoad === 'true') dialog.showModal();
})();
