#!/usr/bin/env python3
import os
import subprocess

PROJECT_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))

EXCLUDE_DIRS = {"build", ".gradle", ".git", "node_modules", ".idea", ".gemini", ".tempmediaStorage"}

def collect_markdown_files(root_dir):
    md_files = []
    for root, dirs, files in os.walk(root_dir):
        dirs[:] = [d for d in dirs if d not in EXCLUDE_DIRS]
        for f in sorted(files):
            if f.endswith(".md"):
                full_path = os.path.join(root, f)
                rel_path = os.path.relpath(full_path, root_dir)
                md_files.append((rel_path, full_path))
    return sorted(md_files, key=lambda x: x[0])

def main():
    md_files = collect_markdown_files(PROJECT_ROOT)
    sections = []
    
    for idx, (rel_path, full_path) in enumerate(md_files, start=1):
        try:
            with open(full_path, "r", encoding="utf-8") as f:
                content = f.read()
            header = f"# Файл {idx}: {rel_path}"
            sections.append(f"{header}\n\n{content.strip()}")
        except Exception as e:
            sections.append(f"# Файл {idx}: {rel_path}\n\n[Ошибка чтения файла: {e}]")

    combined_text = "\n\n---\n\n".join(sections)
    
    # Copy to macOS clipboard using pbcopy
    try:
        process = subprocess.Popen(["pbcopy"], stdin=subprocess.PIPE, text=True, encoding="utf-8")
        process.communicate(input=combined_text)
        copied_to_clipboard = True
    except Exception as e:
        copied_to_clipboard = False
        print(f"Ошибка копирования в буфер обмена: {e}")

    # Also save to scratch for reference
    scratch_out = "/Users/dmitrijcerednicenko/.gemini/antigravity-ide/brain/f0579943-678d-47c2-ae36-e806300214a3/scratch/combined_markdown_bundle.md"
    os.makedirs(os.path.dirname(scratch_out), exist_ok=True)
    with open(scratch_out, "w", encoding="utf-8") as out_f:
        out_f.write(combined_text)

    print(f"Успешно найдено и объединено Markdown-файлов: {len(md_files)}\n")
    print("Список включенных файлов:")
    for idx, (rel_path, _) in enumerate(md_files, start=1):
        print(f"  {idx}. {rel_path}")

    if copied_to_clipboard:
        print("\n✅ Весь текст успешно скопирован в буфер обмена macOS (pbcopy)!")
    print(f"📄 Копия также сохранена в файл: {scratch_out}")

if __name__ == "__main__":
    main()
