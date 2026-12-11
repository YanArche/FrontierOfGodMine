using System;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Threading.Tasks;

// Private Windows x64 test sidecar. ABI declarations match the official SDK 1.11.24259 cdiscord.h.
static class VoidWatchDiscordSdkQa {
    const string Sdk = "discord_partner_sdk.dll";
    const string Gate = "VOIDWATCH_DISCORD_ALLOW_LIVE_TEST";
    const string PublicId = "1579647405186621528";
    const string Community = "https://discord.gg/zsQffdzPwP";
    const string Label = "Наш Discord";
    const string Name = "VoidWatch";
    const string LargeImage = "voidwatch_logo";
    const CallingConvention Cdecl = CallingConvention.Cdecl;
    static readonly ResultCallback ResultHandler = OnResult;
    static int result;

    [StructLayout(LayoutKind.Sequential)] struct Client { public IntPtr opaque; }
    [StructLayout(LayoutKind.Sequential)] struct Activity { public IntPtr opaque; }
    [StructLayout(LayoutKind.Sequential)] struct Button { public IntPtr opaque; }
    [StructLayout(LayoutKind.Sequential)] struct Assets { public IntPtr opaque; }
    [StructLayout(LayoutKind.Sequential)] struct ButtonSpan { public IntPtr ptr; public UIntPtr size; }
    [StructLayout(LayoutKind.Sequential)] struct DString { public IntPtr ptr; public UIntPtr size; }

    [UnmanagedFunctionPointer(Cdecl)]
    delegate void ResultCallback(IntPtr callbackBorrowedResult, IntPtr userData);
    [DllImport("kernel32.dll", EntryPoint="LoadLibraryExW", CharSet=CharSet.Unicode, ExactSpelling=true, SetLastError=true)]
    static extern IntPtr LoadLibraryEx(string path, IntPtr reserved, uint flags);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern int Discord_Client_GetVersionMajor();
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern int Discord_Client_GetVersionMinor();
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern int Discord_Client_GetVersionPatch();
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_RunCallbacks();
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_Init(out Activity self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_Drop(ref Activity self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_SetType(ref Activity self, int value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern int Discord_Activity_Type(ref Activity self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_SetStatusDisplayType(ref Activity self, ref int display);
    [DllImport(Sdk, CallingConvention=Cdecl)] [return: MarshalAs(UnmanagedType.I1)]
    static extern bool Discord_Activity_StatusDisplayType(ref Activity self, out int display);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_SetAssets(ref Activity self, ref Assets value);
    [DllImport(Sdk, CallingConvention=Cdecl)] [return: MarshalAs(UnmanagedType.I1)]
    static extern bool Discord_Activity_Assets(ref Activity self, out Assets value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityAssets_Init(out Assets self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityAssets_Drop(ref Assets self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityAssets_SetLargeImage(ref Assets self, ref DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityAssets_SetLargeText(ref Assets self, ref DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] [return: MarshalAs(UnmanagedType.I1)]
    static extern bool Discord_ActivityAssets_LargeImage(ref Assets self, out DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] [return: MarshalAs(UnmanagedType.I1)]
    static extern bool Discord_ActivityAssets_LargeText(ref Assets self, out DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] [return: MarshalAs(UnmanagedType.I1)]
    static extern bool Discord_ActivityAssets_LargeUrl(ref Assets self, out DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_GetButtons(ref Activity self, out ButtonSpan buttons);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityButton_Label(ref Button self, out DString label);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityButton_Url(ref Button self, out DString url);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Free(IntPtr value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Activity_AddButton(ref Activity self, ref Button value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityButton_Init(out Button self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityButton_Drop(ref Button self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityButton_SetLabel(ref Button self, DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_ActivityButton_SetUrl(ref Button self, DString value);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Client_Init(out Client self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Client_Drop(ref Client self);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Client_SetApplicationId(ref Client self, ulong id);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Client_UpdateRichPresence(
        ref Client self, ref Activity activity, ResultCallback cb, IntPtr free, IntPtr userData);
    [DllImport(Sdk, CallingConvention=Cdecl)] static extern void Discord_Client_ClearRichPresence(ref Client self);
    [DllImport(Sdk, CallingConvention=Cdecl)] [return: MarshalAs(UnmanagedType.I1)]
    static extern bool Discord_ClientResult_Successful(IntPtr borrowed);

    static DString Copy(string value) {
        byte[] bytes = Encoding.UTF8.GetBytes(value);
        IntPtr ptr = Marshal.AllocHGlobal(bytes.Length+1);
        Marshal.Copy(bytes, 0, ptr, bytes.Length);
        Marshal.WriteByte(ptr, bytes.Length, 0);
        return new DString { ptr=ptr, size=(UIntPtr)(uint)bytes.Length };
    }

    static void CheckDll() {
        if (IntPtr.Size!=8) throw new InvalidOperationException("Windows x64 only");
        var dll=Path.Combine(AppDomain.CurrentDomain.BaseDirectory,Sdk);
        if (!File.Exists(dll)) throw new FileNotFoundException("Missing official Discord SDK DLL");
        // Use the private helper directory and System32, never the active directory or arbitrary PATH.
        if (LoadLibraryEx(dll,IntPtr.Zero,0x00000100U|0x00000800U)==IntPtr.Zero)
            throw new System.ComponentModel.Win32Exception(Marshal.GetLastWin32Error());
        if (Discord_Client_GetVersionMajor()!=1 || Discord_Client_GetVersionMinor()!=11 || Discord_Client_GetVersionPatch()!=24259)
            throw new InvalidOperationException("This bridge is pinned to official SDK 1.11.24259");
    }

    static void Compose(ref Activity activity) {
        Discord_Activity_SetType(ref activity,0); // Discord_ActivityTypes_Playing
        // Explicitly display the registered Portal app name, not a local override.
        int display=0; // Discord_StatusDisplayTypes_Name
        Discord_Activity_SetStatusDisplayType(ref activity,ref display);
        Assets assets;
        Discord_ActivityAssets_Init(out assets);
        try {
            DString image=Copy(LargeImage);
            try { Discord_ActivityAssets_SetLargeImage(ref assets,ref image); }
            finally { Marshal.FreeHGlobal(image.ptr); }
            DString caption=Copy(Name);
            try { Discord_ActivityAssets_SetLargeText(ref assets,ref caption); }
            finally { Marshal.FreeHGlobal(caption.ptr); }
            Discord_Activity_SetAssets(ref activity,ref assets);
        } finally { Discord_ActivityAssets_Drop(ref assets); }
        Button button;
        Discord_ActivityButton_Init(out button);
        try {
            DString label=Copy(Label);
            try { Discord_ActivityButton_SetLabel(ref button,label); }
            finally { Marshal.FreeHGlobal(label.ptr); }
            DString url=Copy(Community);
            try { Discord_ActivityButton_SetUrl(ref button,url); }
            finally { Marshal.FreeHGlobal(url.ptr); }
            Discord_Activity_AddButton(ref activity,ref button);
        } finally { Discord_ActivityButton_Drop(ref button); }
    }

    // C ABI returns SDK-owned allocations; match the generated C++ wrapper's free/drop rules.
    static string ReadSdkString(DString value) {
        try {
            int length=checked((int)value.size.ToUInt64());
            if (length==0) return "";
            if (value.ptr==IntPtr.Zero || length>512) throw new InvalidOperationException("Unexpected SDK string");
            byte[] bytes=new byte[length];
            Marshal.Copy(value.ptr,bytes,0,length);
            return new UTF8Encoding(false,true).GetString(bytes);
        } finally { if (value.ptr!=IntPtr.Zero) Discord_Free(value.ptr); }
    }

    static void VerifyComposed(ref Activity activity) {
        int display;
        if (Discord_Activity_Type(ref activity)!=0 ||
            !Discord_Activity_StatusDisplayType(ref activity,out display) || display!=0)
            throw new InvalidOperationException("Playing or name display type not retained");
        Assets copy;
        if (!Discord_Activity_Assets(ref activity,out copy))
            throw new InvalidOperationException("SetAssets did not attach assets");
        try {
            DString str;
            if (!Discord_ActivityAssets_LargeImage(ref copy,out str) || ReadSdkString(str)!=LargeImage)
                throw new InvalidOperationException("Large image key did not round-trip");
            if (!Discord_ActivityAssets_LargeText(ref copy,out str) || ReadSdkString(str)!=Name)
                throw new InvalidOperationException("Image tooltip did not round-trip");
            if (Discord_ActivityAssets_LargeUrl(ref copy,out str)) {
                ReadSdkString(str);
                throw new InvalidOperationException("Image is not intended to add another clickable URL");
            }
        } finally { Discord_ActivityAssets_Drop(ref copy); }

        ButtonSpan span;
        Discord_Activity_GetButtons(ref activity,out span);
        int count=checked((int)span.size.ToUInt64());
        try {
            if (count!=1 || span.ptr==IntPtr.Zero) throw new InvalidOperationException("Expected one button");
            var button=(Button)Marshal.PtrToStructure(span.ptr,typeof(Button));
            DString label,url;
            Discord_ActivityButton_Label(ref button,out label);
            string shown=ReadSdkString(label);
            Discord_ActivityButton_Url(ref button,out url);
            string destination=ReadSdkString(url);
            if (shown!=Label || destination!=Community) throw new InvalidOperationException("Unexpected button");
        } finally {
            if (span.ptr!=IntPtr.Zero) {
                for (int i=0;i<count;i++) {
                    var owned=(Button)Marshal.PtrToStructure(IntPtr.Add(span.ptr,i*IntPtr.Size),typeof(Button));
                    Discord_ActivityButton_Drop(ref owned);
                }
                Discord_Free(span.ptr);
            }
        }
    }

    static void OnResult(IntPtr borrowed, IntPtr unused) {
        try {
            Interlocked.Exchange(ref result, borrowed!=IntPtr.Zero && Discord_ClientResult_Successful(borrowed) ? 1 : -1);
        } catch { Interlocked.Exchange(ref result,-1); }
    }

    static void Pump(int milliseconds) {
        var clock=Stopwatch.StartNew();
        do {
            Discord_RunCallbacks();
            Thread.Sleep(20);
        } while (clock.ElapsedMilliseconds<milliseconds);
    }


    static Process OpenExpectedGame(string pidText, string startText) {
        int pid;long epoch;
        if(!Int32.TryParse(pidText,NumberStyles.None,CultureInfo.InvariantCulture,out pid) || pid<=0 ||
           !Int64.TryParse(startText,NumberStyles.None,CultureInfo.InvariantCulture,out epoch) || epoch<=0) return null;
        Process p=null;
        try {
            p=Process.GetProcessById(pid);
            long start=(long)(p.StartTime.ToUniversalTime()-new DateTime(1970,1,1,0,0,0,DateTimeKind.Utc)).TotalMilliseconds;
            if(p.HasExited||Math.Abs((double)start-epoch)>80 ||
               !(p.ProcessName.Equals("java",StringComparison.OrdinalIgnoreCase)||p.ProcessName.Equals("javaw",StringComparison.OrdinalIgnoreCase))) {
                p.Dispose();return null;
            }
            return p;
        } catch { if(p!=null)p.Dispose(); return null; }
    }

    static bool StopRequested(Task<string> pipe,Process game) {
        try {
            if(game!=null && game.HasExited)return true;
            if(!pipe.IsCompleted)return false;
            if(pipe.IsCanceled||pipe.IsFaulted)return game==null;
            return pipe.Result!=null||game==null;
        } catch { return true; }
    }

    static int WatchOffline(Process game) {
        var input=Task.Factory.StartNew(() => Console.ReadLine(),TaskCreationOptions.LongRunning);
        Console.WriteLine("WATCHING");
        while(!StopRequested(input,game))Thread.Sleep(30);
        Console.WriteLine("STOPPED");
        return 0;
    }

    static int LiveTest(ref Activity activity, Process game) {
        var stop=Task.Factory.StartNew(() => Console.ReadLine(),TaskCreationOptions.LongRunning);
        Client client;
        Discord_Client_Init(out client);
        bool attempted=false;
        try {
            Discord_Client_SetApplicationId(ref client,UInt64.Parse(PublicId,CultureInfo.InvariantCulture));
            if (StopRequested(stop,game)) return 0;
            attempted=true;
            Discord_Client_UpdateRichPresence(ref client,ref activity,ResultHandler,IntPtr.Zero,IntPtr.Zero);
            var time=Stopwatch.StartNew();
            while (!StopRequested(stop,game) && Thread.VolatileRead(ref result)==0 && time.ElapsedMilliseconds<2500)
                Pump(20);
            if (Thread.VolatileRead(ref result)!=1 || StopRequested(stop,game)) {
                Console.WriteLine("UNAVAILABLE");
                return 0;
            }
            Console.WriteLine("READY");
            while (!StopRequested(stop,game)) Pump(20);
            // A clear message or the exact game exiting ends this card. Launcher EOF alone does not.
            return 0;
        } finally {
            if (attempted) {
                Discord_Client_ClearRichPresence(ref client);
                Pump(450);
            }
            Discord_Client_Drop(ref client);
            GC.KeepAlive(ResultHandler);
        }
    }

    public static int Main(string[] args) {
        bool offline=args.Length==1 && args[0]=="--abi";
        bool requested=args.Length==3 && (args[0]=="--armed-game"||args[0]=="--watch-pid");
        bool probe=requested && args[0]=="--watch-pid";
        bool live=requested && args[0]=="--armed-game" && Environment.GetEnvironmentVariable(Gate)=="I_UNDERSTAND_THIS_SHARES_ACTIVITY";
        Process game=null;
        if (probe||live) {
            game=OpenExpectedGame(args[1],args[2]);
            if(game==null){Console.WriteLine("NOT_GAME");return 4;}
            if(probe){using(game) return WatchOffline(game);}
        }
        if (!offline && !live) {
            Console.WriteLine("DISABLED");
            return 2;
        }
        try {
            CheckDll();
            Activity activity;
            Discord_Activity_Init(out activity);
            try {
                Compose(ref activity);
                if (offline) {
                    // This never creates a Client or calls presence/IPC APIs.
                    VerifyComposed(ref activity);
                    Console.WriteLine("PASS: official Discord SDK 1.11.24259 x64: read back Playing, app name display, voidwatch_logo, tooltip VoidWatch, and one community button");
                    return 0;
                }
                return LiveTest(ref activity,game);
            } finally { Discord_Activity_Drop(ref activity); }
        } catch (Exception e) {
            Console.Error.WriteLine("BRIDGE ERROR: "+e.GetType().Name);
            return 3;
        } finally { if (game!=null) game.Dispose(); }
    }
}
