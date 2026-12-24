const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('DesktopPrinter', {
    getPrinters: () => ipcRenderer.invoke('printer:get-list'),

    print: (deviceName) =>
        ipcRenderer.invoke('printer:print', deviceName)
});
