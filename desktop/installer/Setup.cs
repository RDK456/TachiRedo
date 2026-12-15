// Installs TachiRedo for the current user: no administrator rights needed. The library and settings in
// %APPDATA%\TachiRedo are never touched. Built by make.ps1 with the C# compiler that comes with Windows.
using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Windows.Forms;
using Microsoft.Win32;

static class Setup
{
    const string Key = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\TachiRedo";

    [STAThread]
    static int Main(string[] args)
    {
        bool quiet = Array.IndexOf(args, "/quiet") >= 0;
        string dest = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), @"Programs\TachiRedo");
        try
        {
            if (Directory.Exists(dest)) Directory.Delete(dest, true);
            Directory.CreateDirectory(dest);
            var me = Assembly.GetExecutingAssembly();
            string zip = Path.Combine(Path.GetTempPath(), "tachiredo-app.zip");
            using (var from = me.GetManifestResourceStream("app.zip"))
            using (var to = File.Create(zip)) from.CopyTo(to);
            ZipFile.ExtractToDirectory(zip, dest);
            File.Delete(zip);
            using (var from = me.GetManifestResourceStream("uninstall.cmd"))
            using (var to = File.Create(Path.Combine(dest, "uninstall.cmd"))) from.CopyTo(to);

            string exe = Path.Combine(dest, @"TachiRedo\TachiRedo.exe");
            foreach (var folder in new[] { Environment.SpecialFolder.Programs, Environment.SpecialFolder.DesktopDirectory })
            {
                dynamic shell = Activator.CreateInstance(Type.GetTypeFromProgID("WScript.Shell"));
                dynamic link = shell.CreateShortcut(Path.Combine(Environment.GetFolderPath(folder), "TachiRedo.lnk"));
                link.TargetPath = exe;
                link.WorkingDirectory = Path.GetDirectoryName(exe);
                link.Save();
            }
            using (var key = Registry.CurrentUser.CreateSubKey(Key))
            {
                key.SetValue("DisplayName", "TachiRedo");
                key.SetValue("DisplayVersion", "VERSION");
                key.SetValue("Publisher", "TachiRedo");
                key.SetValue("InstallLocation", dest);
                key.SetValue("UninstallString", "\"" + Path.Combine(dest, "uninstall.cmd") + "\"");
            }
            if (Array.IndexOf(args, "/nolaunch") < 0) Process.Start(exe);
            return 0;
        }
        catch (Exception e)
        {
            if (!quiet) MessageBox.Show("TachiRedo could not be installed: " + e.Message + "\nClose TachiRedo if it is open, and try again.", "TachiRedo");
            return 1;
        }
    }
}
