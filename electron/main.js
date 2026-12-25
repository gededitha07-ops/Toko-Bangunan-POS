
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

    win.webContents.setWindowOpenHandler(() => ({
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
    }));
}

// Mengambil daftar printer Windows
ipcMain.handle('printer:get-list', async (event) => {
    try {
        const win = BrowserWindow.fromWebContents(event.sender);

        if (!win || win.isDestroyed()) return [];

        const printers = await win.webContents.getPrintersAsync();

        return printers.map(printer => ({
            name: printer.name,
            displayName: printer.displayName,
            isDefault: printer.isDefault
        }));

    } catch (error) {
        console.error('Gagal mengambil daftar printer:', error);
        return [];
    }
});

// Mengirim struk/laporan ke printer Windows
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
            error: 'Isi cetakan kosong.'
        };
    }

    let printWindow;

    try {
        const sourceWindow = BrowserWindow.fromWebContents(event.sender);

        if (!sourceWindow || sourceWindow.isDestroyed()) {
            return {
                success: false,
                error: 'Jendela aplikasi tidak tersedia.'
            };
        }

        // Periksa apakah printer masih tersedia
        const printers = await sourceWindow.webContents.getPrintersAsync();

        const selectedPrinter = printers.find(
            printer => printer.name === deviceName
        );

        if (!selectedPrinter) {
            return {
                success: false,
                error: 'Printer tidak ditemukan. Periksa koneksi dan pilih ulang printer.'
            };
        }

        // Membuat jendela khusus untuk mencetak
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

        // Menunggu font dan gambar selesai dimuat
        await printWindow.webContents.executeJavaScript(`
            (async () => {
                if (document.fonts && document.fonts.ready) {
                    await document.fonts.ready;
                }

                const images = Array.from(document.images || []);

                await Promise.all(images.map(image => {
                    if (image.complete) {
                        return Promise.resolve();
                    }

                    return new Promise(resolve => {
                        image.onload = resolve;
                        image.onerror = resolve;
                    });
                }));

                await new Promise(resolve => setTimeout(resolve, 300));

                return Boolean(
                    document.body &&
                    document.body.innerHTML.trim()
                );
            })();
        `);

        // Mengirim pekerjaan cetak
        return await new Promise(resolve => {

            printWindow.webContents.print(
                {
                    silent: true,
                    printBackground: true,
                    deviceName: selectedPrinter.name,
                    margins: {
                        marginType: 'none'
                    }
                },
                (success, failureReason) => {

                    if (printWindow && !printWindow.isDestroyed()) {
                        printWindow.close();
                    }

                    resolve({
                        success: success,
                        error: success
                            ? ''
                            : (failureReason || 'Gagal mengirim cetakan ke printer.')
                    });
                }
            );
        });

    } catch (error) {

        if (printWindow && !printWindow.isDestroyed()) {
            printWindow.close();
        }

        console.error('Kesalahan proses cetak:', error);

        return {
            success: false,
            error: error.message || 'Terjadi kesalahan saat mencetak.'
        };
    }
});

// Menjalankan aplikasi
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
