TindaTrack - Windows application image (development preview)

Open TindaTrack.exe. Keep the whole TindaTrack folder together: the launcher,
app directory and runtime directory are all required. Java, JavaFX, Maven and
an editor do not need to be installed to launch this image.

This is not the Windows installer. MySQL Server is NOT bundled or installed.
Before store features can work, MySQL must be configured separately. If it is
not configured, TindaTrack displays a MySQL connection/setup error.

The packaged application reads this user's local connection settings from:
  %LOCALAPPDATA%\TindaTrack\config\database.properties

The safe example is app\config\database.properties.example. It contains no
account name or password. Do not use your development account credentials in
a shared application image. Automatic MySQL deployment is a later task.

No owner account, products, customers, backups or database records are included.
New users need their own empty TindaTrack schema and must create their own owner
account after MySQL setup. Nothing imports store inventory automatically.

This development image was built for Windows x64 using Java 21. A clean-machine
installation test and redistribution-license review remain for later tasks.
