const { app, BrowserWindow, ipcMain } = require('electron');
const path = require('path');

function createWindow() {
    const win = new BrowserWindow({
        width: 1366,
        height: 850,
        minWidth: 1000,
        minHeight: 650,
        title: 'Toko Bangunan POS',
        autoHideMenuBar: true,
        backgroundColor: '#14243b',
        webPreferences: {
            preload: path.join(__dirname, 'preload.js'),
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: true
        }
    });

    win.loadFile(
        path.join(__dirname, '../app/src/main/assets/index.html')
    );

    win.webContents.setWindowOpenHandler(() => {
        return {
            action: 'allow',
            overrideBrowserWindowOptions: {
                autoHideMenuBar: true,
                webPreferences: {
                    preload: path.join(__dirname, 'preload.js'),
                    contextIsolation: true,
                    nodeIntegration: false,
                    sandbox: true
                }
            }
        };
    });
}

// Mengambil daftar printer Windows
ipcMain.handle('printer:get-list', async (event) => {
    const win = BrowserWindow.fromWebContents(event.sender);

    if (!win) return [];

    const printers = await win.webContents.getPrintersAsync();

    return printers.map(printer => ({
        name: printer.name,
        displayName: printer.displayName,
        isDefault: printer.isDefault
    }));
});


// Mengirim cetakan struk ke printer Windows
ipcMain.handle('printer:print', async (event, html, deviceName) => {
    if (typeof deviceName !== 'string' || !deviceName.trim()) {
        return {
            success: false,
            error: 'Printer belum dipilih.'
        };
    }

    if (typeof html !== 'string' || !html.trim()) {
        return {
            success: false,
            error: 'Isi struk kosong.'
        };
    }

    let printWindow;

    try {
        printWindow = new BrowserWindow({
            show: false,
            width: 420,
            height: 800,
            autoHideMenuBar: true,
            webPreferences: {
                contextIsolation: true,
                nodeIntegration: false,
                sandbox: true
            }
        });

        await printWindow.loadURL(
            'data:text/html;charset=utf-8,' + encodeURIComponent(html)
        );

        return await new Promise(resolve => {
            printWindow.webContents.print(
                {
                    silent: true,
                    printBackground: true,
                    deviceName: deviceName,
                    margins: {
                        marginType: 'none'
                    }
                },
                (success, failureReason) => {
                    if (printWindow && !printWindow.isDestroyed()) {
                        printWindow.close();
                    }

                    resolve({
                        success,
                        error: failureReason || ''
                    });
                }
            );
        });

    } catch (error) {
        if (printWindow && !printWindow.isDestroyed()) {
            printWindow.close();
        }

        return {
            success: false,
            error: error.message
        };
    }
});

app.whenReady().then(() => {
    createWindow();

    app.on('activate', () => {
        if (BrowserWindow.getAllWindows().length === 0) {
            createWindow();
        }
    });
});

app.on('window-all-closed', () => {
    if (process.platform !== 'darwin') {
        app.quit();
    }
});

