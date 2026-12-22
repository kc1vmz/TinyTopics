(() => {
    const dialog = document.getElementById('license-dialog');
    const button = document.getElementById('view-license-button');
    button.addEventListener('click', () => {
        dialog.showModal();
        document.getElementById('license-text').scrollTop = 0;
    });
    dialog.addEventListener('close', () => button.focus());
})();
