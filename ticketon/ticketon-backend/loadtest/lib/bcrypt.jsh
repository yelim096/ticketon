// 테스트 계정 비밀번호의 BCrypt 해시를 출력한다 (서버 BCryptPasswordEncoder 와 같은 형식, $2a$10$...)
// 비밀번호는 LOADTEST_PASSWORD 환경변수에서 읽는다. 사용법은 loadtest/README.md "테스트 계정 만들기" 참고
import org.springframework.security.crypto.bcrypt.BCrypt;

String loadtestPassword = System.getenv("LOADTEST_PASSWORD");
if (loadtestPassword == null || loadtestPassword.isBlank()) {
    System.out.println("LOADTEST_PASSWORD 환경변수를 먼저 지정하세요");
} else {
    System.out.println(BCrypt.hashpw(loadtestPassword, BCrypt.gensalt()));
}
/exit
