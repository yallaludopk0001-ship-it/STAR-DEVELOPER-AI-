"""STAR DEVELOPER AI - Automated Testing Engine"""

import os
import subprocess
import json
import tempfile
import logging
from typing import Dict, List, Optional, Any
from pathlib import Path

logger = logging.getLogger(__name__)


class TestingEngine:
    """Automated testing engine for software projects."""

    def __init__(self):
        self.test_results: List[Dict] = []
        self.test_history: Dict[str, List[Dict]] = {}

    def run_unit_tests(
        self,
        project_path: str,
        language: str,
    ) -> Dict[str, Any]:
        """Run unit tests for a project."""
        try:
            project_path = Path(project_path)
            
            if not project_path.exists():
                return {
                    "status": "error",
                    "message": f"Project path not found: {project_path}",
                }
            
            if language == "python":
                return self._run_python_unit_tests(project_path)
            elif language in ["javascript", "typescript"]:
                return self._run_js_unit_tests(project_path)
            elif language == "java":
                return self._run_java_unit_tests(project_path)
            elif language == "go":
                return self._run_go_unit_tests(project_path)
            elif language == "rust":
                return self._run_rust_unit_tests(project_path)
            elif language == "c":
                return self._run_c_unit_tests(project_path)
            elif language == "cpp":
                return self._run_cpp_unit_tests(project_path)
            elif language == "csharp":
                return self._run_csharp_unit_tests(project_path)
            elif language == "php":
                return self._run_php_unit_tests(project_path)
            else:
                return {
                    "status": "unsupported",
                    "message": f"Unit testing not fully implemented for {language}",
                }
                
        except Exception as e:
            logger.error(f"Unit test error: {e}")
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_python_unit_tests(self, project_path: Path) -> Dict:
        """Run Python unit tests."""
        try:
            # Try pytest first
            result = subprocess.run(
                ["python", "-m", "pytest", str(project_path), "-v", "--tb=short"],
                capture_output=True,
                text=True,
                timeout=120,
            )
            
            # Parse pytest output
            passed = result.returncode == 0
            total_lines = result.stdout.count("\n")
            
            # Count failed tests from output
            failed_count = 0
            for line in result.stdout.split("\n"):
                if "FAILED" in line or "ERROR" in line:
                    failed_count += 1
            
            return {
                "status": "passed" if passed else "failed",
                "total_tests": max(failed_count + 1, 1),  # At least 1
                "passed_tests": max(failed_count + 1 - failed_count, 0) if passed else 0,
                "failed_tests": failed_count if not passed else 0,
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except subprocess.TimeoutExpired:
            return {
                "status": "timeout",
                "message": "Unit tests timed out after 2 minutes",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_js_unit_tests(self, project_path: Path) -> Dict:
        """Run JavaScript/TypeScript unit tests."""
        try:
            # Check for package.json and test script
            pkg_json = project_path / "package.json"
            
            if not pkg_json.exists():
                # No project setup, return basic status
                return {
                    "status": "not_configured",
                    "message": "No package.json found, cannot run JS tests",
                }
            
            # Try npm test
            result = subprocess.run(
                ["npm", "test"],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=120,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "failed",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except subprocess.TimeoutExpired:
            return {
                "status": "timeout",
                "message": "JavaScript tests timed out after 2 minutes",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_java_unit_tests(self, project_path: Path) -> Dict:
        """Run Java unit tests."""
        try:
            # Try Maven
            result = subprocess.run(
                ["mvn", "test"],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=180,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "failed",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except subprocess.TimeoutExpired:
            return {
                "status": "timeout",
                "message": "Java tests timed out after 3 minutes",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_go_unit_tests(self, project_path: Path) -> Dict:
        """Run Go unit tests."""
        try:
            result = subprocess.run(
                ["go", "test", "-v", "./..."],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=120,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "failed",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except subprocess.TimeoutExpired:
            return {
                "status": "timeout",
                "message": "Go tests timed out after 2 minutes",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_rust_unit_tests(self, project_path: Path) -> Dict:
        """Run Rust unit tests."""
        try:
            result = subprocess.run(
                ["cargo", "test"],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=180,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "failed",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except subprocess.TimeoutExpired:
            return {
                "status": "timeout",
                "message": "Rust tests timed out after 3 minutes",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_c_unit_tests(self, project_path: Path) -> Dict:
        """Run C unit tests."""
        try:
            # Look for test files
            test_files = list(project_path.glob("*test*.c"))
            exe_files = list(project_path.glob("test"))
            
            if not test_files and not exe_files:
                return {
                    "status": "no_tests_found",
                    "message": "No C test files found",
                }
            
            # Compile and run tests
            compiled = False
            for test_file in test_files:
                exe_name = test_file.stem
                compile_result = subprocess.run(
                    ["gcc", str(test_file), "-o", exe_name],
                    capture_output=True,
                    text=True,
                    timeout=30,
                )
                
                if compile_result.returncode == 0:
                    compiled = True
                    run_result = subprocess.run(
                        [f"./{exe_name}"],
                        capture_output=True,
                        text=True,
                        timeout=30,
                    )
                    
                    return {
                        "status": "passed" if run_result.returncode == 0 else "failed",
                        "output": run_result.stdout,
                        "errors": run_result.stderr,
                        "return_code": run_result.returncode,
                    }
            
            if not compiled:
                # Try compiling main.c
                main_c = project_path / "main.c"
                if main_c.exists():
                    compile_result = subprocess.run(
                        ["gcc", str(main_c), "-o", "main"],
                        capture_output=True,
                        text=True,
                        timeout=30,
                    )
                    
                    if compile_result.returncode == 0:
                        run_result = subprocess.run(
                            ["./main"],
                            capture_output=True,
                            text=True,
                            timeout=30,
                        )
                        
                        return {
                            "status": "passed" if run_result.returncode == 0 else "failed",
                            "output": run_result.stdout,
                            "errors": run_result.stderr,
                            "return_code": run_result.returncode,
                        }
            
            return {
                "status": "error",
                "message": "Could not compile C tests",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_cpp_unit_tests(self, project_path: Path) -> Dict:
        """Run C++ unit tests."""
        try:
            # Look for test files
            test_files = list(project_path.glob("*test*.cpp"))
            
            if not test_files:
                # Try compiling and running main.cpp
                main_cpp = project_path / "main.cpp"
                if main_cpp.exists():
                    compile_result = subprocess.run(
                        ["g++", str(main_cpp), "-o", "main"],
                        capture_output=True,
                        text=True,
                        timeout=30,
                    )
                    
                    if compile_result.returncode == 0:
                        run_result = subprocess.run(
                            ["./main"],
                            capture_output=True,
                            text=True,
                            timeout=30,
                        )
                        
                        return {
                            "status": "passed" if run_result.returncode == 0 else "failed",
                            "output": run_result.stdout,
                            "errors": run_result.stderr,
                            "return_code": run_result.returncode,
                        }
                
                return {
                    "status": "no_tests_found",
                    "message": "No C++ test files found",
                }
            
            # Compile test file
            for test_file in test_files:
                exe_name = test_file.stem
                compile_result = subprocess.run(
                    ["g++", str(test_file), "-o", exe_name],
                    capture_output=True,
                    text=True,
                    timeout=30,
                )
                
                if compile_result.returncode == 0:
                    run_result = subprocess.run(
                        [f"./{exe_name}"],
                        capture_output=True,
                        text=True,
                        timeout=30,
                    )
                    
                    return {
                        "status": "passed" if run_result.returncode == 0 else "failed",
                        "output": run_result.stdout,
                        "errors": run_result.stderr,
                        "return_code": run_result.returncode,
                    }
            
            return {
                "status": "error",
                "message": "Could not compile C++ tests",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_csharp_unit_tests(self, project_path: Path) -> Dict:
        """Run C# unit tests."""
        try:
            # Check for .NET project
            csproj_files = list(project_path.glob("*.csproj"))
            
            if not csproj_files:
                return {
                    "status": "no_project",
                    "message": "No .NET project file found",
                }
            
            # Try dotnet test
            result = subprocess.run(
                ["dotnet", "test", str(csproj_files[0])],
                capture_output=True,
                text=True,
                timeout=180,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "failed",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except subprocess.TimeoutExpired:
            return {
                "status": "timeout",
                "message": "C# tests timed out after 3 minutes",
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _run_php_unit_tests(self, project_path: Path) -> Dict:
        """Run PHP unit tests."""
        try:
            # Check for phpunit
            phpunit = shutil.which("phpunit")
            
            if not phpunit:
                # Try composer install then phpunit
                composer_result = subprocess.run(
                    ["composer", "install"],
                    cwd=project_path,
                    capture_output=True,
                    text=True,
                    timeout=120,
                )
                
                if composer_result.returncode != 0:
                    return {
                        "status": "composer_error",
                        "message": "Composer install failed",
                        "output": composer_result.stdout,
                        "errors": composer_result.stderr,
                    }
            
            # Run phpunit
            result = subprocess.run(
                ["phpunit"],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=120,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "failed",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def run_static_analysis(
        self,
        project_path: str,
        language: str,
    ) -> Dict[str, Any]:
        """Run static code analysis."""
        try:
            project_path = Path(project_path)
            
            if not project_path.exists():
                return {
                    "status": "error",
                    "message": f"Project path not found: {project_path}",
                }
            
            if language == "python":
                return self._python_static_analysis(project_path)
            elif language in ["javascript", "typescript"]:
                return self._js_static_analysis(project_path)
            elif language == "java":
                return self._java_static_analysis(project_path)
            elif language == "go":
                return self._go_static_analysis(project_path)
            elif language == "rust":
                return self._rust_static_analysis(project_path)
            else:
                return {
                    "status": "unsupported",
                    "message": f"Static analysis not fully implemented for {language}",
                }
                
        except Exception as e:
            logger.error(f"Static analysis error: {e}")
            return {
                "status": "error",
                "message": str(e),
            }

    def _python_static_analysis(self, project_path: Path) -> Dict:
        """Run Python static analysis (flake8)."""
        try:
            result = subprocess.run(
                ["python", "-m", "flake8", str(project_path), "--max-complexity=10"],
                capture_output=True,
                text=True,
                timeout=60,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "issues_found",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
                "issues_count": len(result.stdout.split("\n")) if result.stdout else 0,
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _js_static_analysis(self, project_path: Path) -> Dict:
        """Run JavaScript static analysis (ESLint)."""
        try:
            # Check for eslint
            has_eslint = (project_path / "node_modules" / ".bin" / "eslint").exists()
            
            if has_eslint:
                result = subprocess.run(
                    ["npx", "eslint", "."],
                    cwd=project_path,
                    capture_output=True,
                    text=True,
                    timeout=60,
                )
            else:
                # Install eslint first
                install_result = subprocess.run(
                    ["npm", "install", "eslint"],
                    cwd=project_path,
                    capture_output=True,
                    text=True,
                    timeout=120,
                )
                
                if install_result.returncode != 0:
                    return {
                        "status": "install_error",
                        "message": "ESLint installation failed",
                        "output": install_result.stdout,
                        "errors": install_result.stderr,
                    }
                
                result = subprocess.run(
                    ["npx", "eslint", "."],
                    cwd=project_path,
                    capture_output=True,
                    text=True,
                    timeout=60,
                )
            
            return {
                "status": "passed" if result.returncode == 0 else "issues_found",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _java_static_analysis(self, project_path: Path) -> Dict:
        """Run Java static analysis."""
        try:
            # Try using checkstyle or sonarqube - simplified
            # Look for checkstyle config
            checkstyle = list(project_path.glob("**/checkstyle*.xml"))
            
            return {
                "status": "not_configured",
                "message": "Java static analysis not fully configured",
                "checkstyle_files": [str(f) for f in checkstyle],
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _go_static_analysis(self, project_path: Path) -> Dict:
        """Run Go static analysis."""
        try:
            result = subprocess.run(
                ["go", "vet", "./..."],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=60,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "issues_found",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def _rust_static_analysis(self, project_path: Path) -> Dict:
        """Run Rust static analysis."""
        try:
            result = subprocess.run(
                ["cargo", "check"],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=120,
            )
            
            return {
                "status": "passed" if result.returncode == 0 else "issues_found",
                "output": result.stdout,
                "errors": result.stderr,
                "return_code": result.returncode,
            }
        except Exception as e:
            return {
                "status": "error",
                "message": str(e),
            }

    def generate_test_report(
        self,
        project_name: str,
        test_results: List[Dict],
    ) -> Dict[str, Any]:
        """Generate a comprehensive test report."""
        total_tests = len(test_results)
        passed = sum(1 for r in test_results if r.get("status") in ["passed", "success"])
        failed = sum(1 for r in test_results if r.get("status") in ["failed", "error"])
        
        report = {
            "project_name": project_name,
            "total_test_suites": total_tests,
            "passed": passed,
            "failed": failed,
            "success_rate": round((passed / total_tests * 100) if total_tests > 0 else 0, 2),
            "test_details": test_results,
            "generated_at": __import__("datetime").datetime.utcnow().isoformat(),
        }
        
        # Store in history
        if project_name not in self.test_history:
            self.test_history[project_name] = []
        
        self.test_history[project_name].append(report)
        
        return report