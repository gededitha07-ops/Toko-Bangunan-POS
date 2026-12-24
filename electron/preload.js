const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('DesktopPrinter', {
    getPrinters: () => ipcRenderer.invoke('printer:get-list'),

    print: (html, deviceName) =>
    ipcRenderer.invoke('printer:print', html, deviceName)
});
