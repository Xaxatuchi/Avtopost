// Минимальное средство запуска готовой сборки на Windows.
#include <windows.h>
#include <stdio.h>
#include <wchar.h>
#include <process.h>
int main(void) {
    wchar_t file[32768];
    SetConsoleOutputCP(CP_UTF8);
    SetConsoleTitleW(L"Автопост  |  Инциденты на транспорте");
    DWORD count=GetModuleFileNameW(NULL,file,32768);
    if (!count || count>=32768) return 1;
    wchar_t *slash=wcsrchr(file,L'\\');
    if (!slash) return 1;
    *slash=0;
    if (!SetCurrentDirectoryW(file) || GetFileAttributesW(L"runtime\\bin\\java.exe")==INVALID_FILE_ATTRIBUTES ||
        GetFileAttributesW(L"app\\avtopost.jar")==INVALID_FILE_ATTRIBUTES) {
        puts("Извлеките весь архив в одну папку, затем запустите Start.exe из этой папки.");
    } else {
        puts("Автопост  |  Автотранспорт, вариант 3");
        puts("Подождите, пока откроется браузер. Не закрывайте это окно.");
        fflush(stdout);
        intptr_t code=_wspawnl(_P_WAIT,L"runtime\\bin\\java.exe",L"java.exe",L"-Dfile.encoding=UTF-8",
                                L"-Dstdout.encoding=UTF-8",L"-Dstderr.encoding=UTF-8",L"-jar",L"app\\avtopost.jar",
                                L"--app.open-browser=true",(wchar_t*)NULL);
        if(code==0)return 0;
        puts("Проверьте, не запущена ли другая копия программы. Подробности указаны выше.");
    }
    puts("Нажмите Enter для выхода.");
    getchar(); return 1;
}
