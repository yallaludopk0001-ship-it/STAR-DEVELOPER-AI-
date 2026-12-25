"""STAR DEVELOPER AI - AI Coding Engine"""

import os
import json
import subprocess
import tempfile
import logging
from typing import Dict, List, Optional, Any, Tuple
from pathlib import Path

from ..router.router import AIRouter

logger = logging.getLogger(__name__)


class CodingEngine:
    """AI-powered coding engine for code generation and project management."""
    
    def __init__(self, router: AIRouter, model_manager: Optional[Any] = None):
        self.router = router
        self.model_manager = model_manager
        self.supported_languages = {
            "python", "javascript", "typescript", "java", "kotlin",
            "c", "cpp", "csharp", "php", "go", "rust", "sql",
            "html", "css", "css3"
        }
    
    def generate_project_structure(
        self,
        project_description: str,
        technology: str = "python",
        framework: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Generate a complete project structure based on natural language description."""
        
        if technology not in self.supported_languages:
            technology = "python"
        
        # Use AI to generate project structure
        prompt = f"""Generate a complete software project structure for: {project_description}

Technology: {technology}
Framework: {framework or "None"}

Provide:
1. Directory structure (list of files and folders)
2. Brief description of each file's purpose
3. Key configuration files needed
4. Entry point file

Keep it concise and practical. Return as JSON format."""
        
        # Generate using AI
        project_structure = self._generate_with_ai(prompt, technology=technology)
        
        return project_structure
    
    def _generate_with_ai(
        self, 
        prompt: str,
        model_name: Optional[str] = None,
        technology: str = "python",
    ) -> Dict[str, Any]:
        """Generate code using AI model."""
        # Select appropriate model based on task
        if not model_name:
            selection = self.router.select_model("coding")
            if selection:
                provider_name, model_name = selection
            else:
                model_name = "gpt-3.5-turbo"  # Fallback
        
        # Prepare messages
        messages = [
            {"role": "system", "content": "You are a senior software engineer. Generate complete, functional code structures."},
            {"role": "user", "content": prompt},
        ]
        
        try:
            response, metadata, actual_provider = self.router.route_request(
                "coding",
                messages,
                max_retries=2,
            )
            
            if response:
                # Parse the JSON response
                try:
                    structure = json.loads(response)
                    return structure
                except json.JSONDecodeError:
                    # Return as text if not JSON
                    return {"structure": response}
            else:
                return self._get_fallback_structure(technology)
                
        except Exception as e:
            logger.error(f"AI code generation error: {e}")
            return self._get_fallback_structure(technology)
    
    def _get_fallback_structure(self, technology: str) -> Dict[str, Any]:
        """Get fallback project structure."""
        if technology == "python":
            return {
                "directory": {
                    "name": "my_project",
                    "files": [
                        {"name": "main.py", "description": "Main entry point"},
                        {"name": "requirements.txt", "description": "Dependencies"},
                        {"name": "config.py", "description": "Configuration"},
                        {"name": "utils/", "description": "Utility modules", "is_dir": True},
                    ],
                    "root_files": ["README.md"],
                }
            }
        elif technology in ["javascript", "typescript"]:
            return {
                "directory": {
                    "name": "my_project",
                    "files": [
                        {"name": "index.js", "description": "Main entry point"},
                        {"name": "package.json", "description": "Dependencies"},
                        {"name": "README.md", "description": "Documentation"},
                    ],
                    "root_files": ["index.html"],
                }
            }
        else:
            return {"directory": {"name": "my_project", "files": []}}
    
    def generate_source_code(
        self,
        description: str,
        language: str,
        framework: Optional[str] = None,
        existing_code: Optional[str] = None,
    ) -> str:
        """Generate source code and return the provider's text response."""
        if language not in self.supported_languages:
            language = "python"
        prompt_parts = [f"Generate {language} source code:", f"Description: {description}"]
        if framework:
            prompt_parts.append(f"Framework: {framework}")
        if existing_code:
            prompt_parts.append(f"Modify/extend this existing code:\\n{existing_code}")
        prompt_parts.append("Return only the code, no explanations or markdown formatting.")
        messages = [
            {"role": "system", "content": "You are a senior software engineer. Return complete, safe, functional source code."},
            {"role": "user", "content": "\\n".join(prompt_parts)},
        ]
        try:
            response, metadata, provider_name = self.router.route_request("coding", messages, max_retries=3)
            if response:
                return response
            logger.error("Code generation failed: %s", metadata)
        except Exception:
            logger.exception("AI source-code generation failed")
        return "# Code generation failed: no configured AI provider succeeded"

    def read_project(self, project_path: str) -> Dict[str, Any]:
        """Read and understand an existing project."""
        project_path = Path(project_path)
        
        if not project_path.exists():
            return {"error": "Project path does not exist"}
        
        structure = {
            "path": str(project_path),
            "files": [],
            "directories": [],
            "total_files": 0,
        }
        
        for item in project_path.rglob("*"):
            rel_path = item.relative_to(project_path)
            
            if item.is_file():
                structure["files"].append({
                    "path": str(rel_path),
                    "name": item.name,
                    "extension": item.suffix,
                    "size": item.stat().st_size if item.exists() else 0,
                })
                structure["total_files"] += 1
            elif item.is_dir():
                structure["directories"].append({
                    "path": str(rel_path),
                    "name": item.name,
                })
        
        return structure
    
    def write_file(
        self,
        project_path: str,
        file_path: str,
        content: str,
        create_parents: bool = True,
    ) -> bool:
        """Write a file to the project."""
        try:
            full_path = Path(project_path) / file_path
            
            # Create parent directories if needed
            if create_parents:
                full_path.parent.mkdir(parents=True, exist_ok=True)
            
            # Write file
            full_path.write_text(content, encoding="utf-8")
            
            logger.info(f"Written file: {full_path}")
            return True
            
        except Exception as e:
            logger.error(f"Failed to write file {file_path}: {e}")
            return False
    
    def delete_file(
        self,
        project_path: str,
        file_path: str,
    ) -> bool:
        """Delete a file from the project."""
        try:
            full_path = Path(project_path) / file_path
            
            if full_path.exists():
                full_path.unlink()
                logger.info(f"Deleted file: {full_path}")
                return True
            else:
                logger.warning(f"File not found: {full_path}")
                return False
                
        except Exception as e:
            logger.error(f"Failed to delete file {file_path}: {e}")
            return False
    
    def detect_and_fix_errors(
        self,
        project_path: str,
        language: str,
    ) -> List[Dict[str, Any]]:
        """Detect and fix compilation/runtime errors in a project."""
        errors = []
        
        try:
            # Run appropriate compiler/linter
            if language == "python":
                errors = self._check_python_errors(project_path)
            elif language in ["javascript", "typescript"]:
                errors = self._check_js_errors(project_path)
            elif language == "java":
                errors = self._check_java_errors(project_path)
            elif language == "c":
                errors = self._check_c_errors(project_path)
            elif language == "cpp":
                errors = self._check_cpp_errors(project_path)
            elif language == "go":
                errors = self._check_go_errors(project_path)
            elif language == "rust":
                errors = self._check_rust_errors(project_path)
            elif language == "php":
                errors = self._check_php_errors(project_path)
            elif language == "csharp":
                errors = self._check_csharp_errors(project_path)
            else:
                errors.append({
                    "type": "unsupported_language",
                    "message": f"Error detection not supported for {language}",
                    "severity": "info",
                })
                
        except Exception as e:
            logger.error(f"Error detection failed: {e}")
            errors.append({
                "type": "detection_error",
                "message": str(e),
                "severity": "error",
            })
        
        return errors
    
    def _check_python_errors(self, project_path: str) -> List[Dict]:
        """Check Python project for errors."""
        errors = []
        
        try:
            # Run python -m py_compile on main files
            import subprocess
            result = subprocess.run(
                ["python", "-m", "py_compile", str(Path(project_path) / "main.py"),
                 "--errors"],
                capture_output=True,
                text=True,
                timeout=30,
            )
            
            if result.returncode != 0:
                errors.append({
                    "type": "syntax_error",
                    "message": result.stderr,
                    "severity": "error",
                    "file": "main.py",
                })
            
            # Run flake8 for linting
            result = subprocess.run(
                ["python", "-m", "flake8", str(project_path),
                 "--max-complexity=10"],
                capture_output=True,
                text=True,
                timeout=60,
            )
            
            if result.stdout:
                errors.append({
                    "type": "linting_error",
                    "message": result.stdout,
                    "severity": "warning",
                    "file": "multiple",
                })
                
        except Exception as e:
            errors.append({
                "type": "check_error",
                "message": str(e),
                "severity": "error",
            })
        
        return errors
    
    def run_tests(
        self,
        project_path: str,
        language: str,
    ) -> Dict[str, Any]:
        """Run tests for a project."""
        try:
            if language == "python":
                return self._run_python_tests(project_path)
            elif language in ["javascript", "typescript"]:
                return self._run_js_tests(project_path)
            elif language == "java":
                return self._run_java_tests(project_path)
            elif language == "go":
                return self._run_go_tests(project_path)
            elif language == "rust":
                return self._run_rust_tests(project_path)
            else:
                return {"status": "unsupported", "message": f"Testing not fully implemented for {language}"}
        except Exception as e:
            return {"status": "error", "message": str(e)}
    
    def _run_python_tests(self, project_path: str) -> Dict:
        """Run Python tests."""
        try:
            result = subprocess.run(
                ["python", "-m", "pytest", str(project_path), "-v"],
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
            return {"status": "error", "message": str(e)}
    
    def _run_js_tests(self, project_path: str) -> Dict:
        """Run JavaScript/TypeScript tests."""
        try:
            # Try npm test first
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
        except Exception as e:
            return {"status": "error", "message": str(e)}
    
    def _run_java_tests(self, project_path: str) -> Dict:
        """Run Java tests."""
        try:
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
        except Exception as e:
            return {"status": "error", "message": str(e)}
    
    def _run_go_tests(self, project_path: str) -> Dict:
        """Run Go tests."""
        try:
            result = subprocess.run(
                ["go", "test", "./..."],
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
            return {"status": "error", "message": str(e)}
    
    def _run_rust_tests(self, project_path: str) -> Dict:
        """Run Rust tests."""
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
        except Exception as e:
            return {"status": "error", "message": str(e)}
    
    def refactor_code(
        self,
        code: str,
        language: str,
        refactoring_type: str = "general",
    ) -> str:
        """Refactor code using AI."""
        
        if language not in self.supported_languages:
            language = "python"
        
        prompt = f"""Refactor the following {language} code.

Refactoring type: {refactoring_type}

Goals:
- Improve code quality and readability
- Maintain existing functionality
- Follow best practices for {language}
- Optimize performance where possible

Return only the refactored code, no explanations."""

        # Generate refactored code
        refactored = self._generate_with_ai(prompt)
        
        return refactored if refactored else code