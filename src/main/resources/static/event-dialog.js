(() => {
    const dialog = document.getElementById('create-event-dialog');
    const openButton = document.getElementById('create-event-button');
    openButton.addEventListener('click', () => dialog.showModal());
    document.getElementById('cancel-create-event').addEventListener('click', () => dialog.close());
    dialog.addEventListener('close', () => openButton.focus());
    if (dialog.dataset.openOnLoad === 'true') dialog.showModal();
})();
