"""Compatibility entry point: generate the current DB10 report."""
from pathlib import Path
import runpy

if __name__ == '__main__':
    print("Generating current DB10 report; historical report sources are in docs/archive/pre-db10.")
    runpy.run_path(str(Path(__file__).resolve().parents[1] / 'scripts' / 'generate_db10_report.py'), run_name='__main__')
