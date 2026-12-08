/*----------------------------------------------------------------------------*/
/* Copyright (c) 2017-2019 FIRST. All Rights Reserved.                        */
/*----------------------------------------------------------------------------*/

package frc.robot;

import com.studica.frc.MockDS;

import edu.wpi.first.wpilibj.TimedRobot;
import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.CommandScheduler;

public class Robot extends TimedRobot {

    private MockDS ds;
    // Flag usada pelo exemplo oficial da Studica para não repetir enable/disable
 
    //Obtendo o commando autonomo para puxar do container
    private Command m_autonomousCommand;
    //Importando subsistema do painel
    private RobotContainer m_robotContainer;

    @Override
    public void robotInit() {
        //Intanciando a objeto
        m_robotContainer = new RobotContainer();

        // Estado inicial: robô desabilitado.
        ds = new MockDS();
        
    }

    
@Override
public void robotPeriodic() {

    //Os estados são trocados de acordo com o botão de emergencia
    if(m_robotContainer.controlPanelSubsystem.getEStop())
    {
        ds.disable();
        //Para quando for pressionad
        
    }else{
        ds.enable();
        //Para quando for solto
    }

   /*  emergencyPressed =
        !m_robotContainer.controlPanelSubsystem.getEStop();

    startPressed =
        m_robotContainer.controlPanelSubsystem.getStartButton();
    // Lê os botões

    // A emergência sempre tem prioridade
    if (m_robotContainer.controlPanelSubsystem.getEStop() && active) {

            ds.disable();
            
            active = false;
            
            m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
            m_robotContainer.controlPanelSubsystem.setLedRunning(active);
            // Interrompe os comandos em execução
            CommandScheduler.getInstance().cancelAll();
            
            
        } else if (m_robotContainer.controlPanelSubsystem.getStartButton() && !active) {
            
            ds.enable();;
            
            active = true;
            
            
            m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
            m_robotContainer.controlPanelSubsystem.setLedRunning(active);
        }
        m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
        m_robotContainer.controlPanelSubsystem.setLedRunning(active); */

    // Executa o Command Scheduler
    CommandScheduler.getInstance().run();
}


    @Override
    public void disabledInit() {

    
    //Cancela qualquel comando em execução quando desabilitado
    CommandScheduler.getInstance().cancelAll();
    //m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
    
    
    
    }
    @Override
    public void disabledPeriodic() {
        //CommandScheduler.getInstance().getSubsystem(new ControlPanelSubsystem());
       
    }

    @Override
    public void autonomousInit() {
        
        
       
        //Armazenad o comando autonomo puxando direto do container
        m_autonomousCommand = m_robotContainer.getAutonomousCommand();

        //executado o comando autonomo(no caso não possui nenhum)
        if (m_autonomousCommand != null) {
          m_autonomousCommand.schedule();
        }
    }
    
  }